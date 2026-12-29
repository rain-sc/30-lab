package com.thirtylab.feed.service;

import com.thirtylab.betting.dto.PlaceBetRequest;
import com.thirtylab.betting.model.BetType;
import com.thirtylab.betting.model.PrizeTier;
import com.thirtylab.betting.model.Ticket;
import com.thirtylab.betting.service.BettingService;
import com.thirtylab.draw.model.Draw;
import com.thirtylab.draw.model.DrawStatus;
import com.thirtylab.draw.repository.DrawRepository;
import com.thirtylab.feed.dto.FeedEvent;
import com.thirtylab.settings.service.GameSettingsService;
import com.thirtylab.settlement.service.SettlementService;
import com.thirtylab.wallet.service.WalletService;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/** 用 mock 的 SimpMessagingTemplate 接住推播，檢查下注、結算後推了什麼 */
@SpringBootTest
@ActiveProfiles("test")
class FeedPublisherIntegrationTest {

    private static final Instant BET_TIME = Instant.parse("2026-10-20T03:02:00Z");
    private static final Instant SETTLE_TIME = Instant.parse("2026-10-20T03:05:01Z");
    private static final String DRAW_NO = "20261020-0037";
    private static final Instant DRAW_AT = Instant.parse("2026-10-20T03:05:00Z");
    private static final List<Integer> NUMBERS = List.of(1, 2, 3, 4, 5, 6);
    /** 中 3 個正碼 = 七獎 */
    private static final List<Integer> SEVENTH = List.of(1, 2, 3, 10, 11, 12);
    private static final List<Integer> NO_WIN = List.of(10, 11, 12, 13, 14, 15);

    @MockitoBean
    private SimpMessagingTemplate messagingTemplate;

    @Autowired private BettingService bettingService;
    @Autowired private SettlementService settlementService;
    @Autowired private WalletService walletService;
    @Autowired private DrawRepository drawRepository;
    @Autowired private GameSettingsService settingsService;
    @Autowired private MongoTemplate mongoTemplate;

    @BeforeEach
    void clean() {
        for (String c : List.of("users", "wallets", "wallet_transactions", "tickets", "draws", "game_settings")) {
            mongoTemplate.getCollection(c).deleteMany(new Document());
        }
        settingsService.evictCache();
        player("u1", "小美");
        player("u2", "阿明");
        clearInvocations(messagingTemplate);
    }

    @Test
    void betsArePushedWithPublicInfoOnly() {
        bet("u1", SEVENTH, NO_WIN);

        FeedEvent e = sentEvents().getFirst();
        assertThat(e.type()).isEqualTo(FeedEvent.Type.BET);
        assertThat(e.nickname()).isEqualTo("小美");
        assertThat(e.drawNo()).isEqualTo(DRAW_NO);
        assertThat(e.betType()).isEqualTo(BetType.SINGLE);
        assertThat(e.lines()).isEqualTo(2);
        assertThat(e.amount()).isEqualTo(20);
        assertThat(e.tier()).isNull();
    }

    @Test
    void retryingTheSameBetDoesNotPushAgain() {
        PlaceBetRequest req = PlaceBetRequest.single(DRAW_NO, UUID.randomUUID().toString(), List.of(SEVENTH));
        bettingService.place("u1", req, BET_TIME);
        bettingService.place("u1", req, BET_TIME);

        assertThat(sentEvents()).hasSize(1);
    }

    @Test
    void winnersArePushedAfterSettlementHighestFirst() {
        bet("u1", SEVENTH);
        bet("u2", SEVENTH, SEVENTH);
        bet("u2", NO_WIN);
        saveDrawnDraw();
        clearInvocations(messagingTemplate);

        settlementService.settleNext(SETTLE_TIME).orElseThrow();

        List<FeedEvent> wins = sentEvents().stream().filter(e -> e.type() == FeedEvent.Type.WIN).toList();
        assertThat(wins).extracting(FeedEvent::nickname).containsExactly("阿明", "小美");
        assertThat(wins.getFirst().tier()).isEqualTo(PrizeTier.SEVENTH);
        assertThat(wins.getFirst().lines()).isEqualTo(2);
        assertThat(wins.getFirst().amount()).isEqualTo(80);   // 七獎 40 × 2（測試環境的獎金）
    }

    @Test
    void aBrokenFeedDoesNotBreakBettingOrSettlement() {
        doThrow(new IllegalStateException("broker down")).when(messagingTemplate).convertAndSend(eq(FeedEvent.TOPIC), any(Object.class));

        String ticketId = bet("u1", SEVENTH);
        saveDrawnDraw();
        settlementService.settleNext(SETTLE_TIME).orElseThrow();

        assertThat(mongoTemplate.findById(ticketId, Ticket.class).getPayout()).isEqualTo(40);
        assertThat(drawRepository.findByDrawNo(DRAW_NO).orElseThrow().getStatus()).isEqualTo(DrawStatus.SETTLED);
    }

    private List<FeedEvent> sentEvents() {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(messagingTemplate, atLeastOnce()).convertAndSend(eq(FeedEvent.TOPIC), captor.capture());
        return captor.getAllValues().stream().map(FeedEvent.class::cast).toList();
    }

    @SafeVarargs
    private String bet(String userId, List<Integer>... lines) {
        return bettingService.place(userId, PlaceBetRequest.single(DRAW_NO, UUID.randomUUID().toString(), List.of(lines)), BET_TIME)
                .ticket().id();
    }

    private void player(String id, String nickname) {
        mongoTemplate.getCollection("users").insertOne(new Document("_id", id).append("username", id).append("nickname", nickname));
        walletService.getOrOpen(id);
    }

    private void saveDrawnDraw() {
        Draw draw = new Draw();
        draw.setDrawNo(DRAW_NO);
        draw.setStatus(DrawStatus.DRAWN);
        draw.setOpenAt(DRAW_AT.minusSeconds(300));
        draw.setCloseAt(DRAW_AT.minusSeconds(15));
        draw.setDrawAt(DRAW_AT);
        draw.setNumbers(NUMBERS);
        draw.setSpecialNumber(7);
        drawRepository.save(draw);
    }

}
