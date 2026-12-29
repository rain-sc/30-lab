package com.thirtylab.settings.service;

import com.thirtylab.betting.dto.PlaceBetRequest;
import com.thirtylab.betting.model.Ticket;
import com.thirtylab.betting.repository.TicketRepository;
import com.thirtylab.betting.service.BettingService;
import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.draw.model.Draw;
import com.thirtylab.draw.model.DrawStatus;
import com.thirtylab.draw.repository.DrawRepository;
import com.thirtylab.settings.model.BettingLimits;
import com.thirtylab.settings.model.Bonuses;
import com.thirtylab.settings.model.GameSettings;
import com.thirtylab.settings.model.PrizeTable;
import com.thirtylab.settlement.service.SettlementService;
import com.thirtylab.system.service.MaintenanceService;
import com.thirtylab.wallet.model.Wallet;
import com.thirtylab.wallet.model.WalletTransaction;
import com.thirtylab.wallet.service.WalletService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 遊戲設定的版本、「下一期生效」、維護模式。
 * 每個測試前後都清掉 game_settings 和快取：其他測試要的是「從 application-test.properties 建出來的 version 1」。
 */
@SpringBootTest
@ActiveProfiles("test")
class GameSettingsIntegrationTest {

    private static final Instant BET_TIME = Instant.parse("2026-10-20T03:02:00Z");
    private static final Instant SETTLE_TIME = Instant.parse("2026-10-20T03:05:01Z");
    private static final String DRAW_NO = "20261020-0037";
    private static final Instant DRAW_AT = Instant.parse("2026-10-20T03:05:00Z");
    private static final List<Integer> NUMBERS = List.of(1, 2, 3, 4, 5, 6);
    private static final int SPECIAL = 7;
    /** 中 3 個正碼 = 七獎 */
    private static final List<Integer> SEVENTH = List.of(1, 2, 3, 10, 11, 12);

    // application-test.properties 的獎金
    private static final PrizeTable TEST_PRIZES = new PrizeTable(1_000_000, 20, 500_000, 50_000, 9_600, 640, 320, 40);
    private static final PrizeTable NEW_PRIZES = new PrizeTable(2_000_000, 30, 600_000, 60_000, 9_000, 800, 400, 100);

    @Autowired
    private GameSettingsService settingsService;

    @Autowired
    private MaintenanceService maintenanceService;

    @Autowired
    private BettingService bettingService;

    @Autowired
    private SettlementService settlementService;

    @Autowired
    private WalletService walletService;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private DrawRepository drawRepository;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    @AfterEach
    void clean() {
        mongoTemplate.remove(new Query(), GameSettings.class);
        mongoTemplate.remove(new Query(), Ticket.class);
        mongoTemplate.remove(new Query(), Draw.class);
        mongoTemplate.remove(new Query(), Wallet.class);
        mongoTemplate.remove(new Query(), WalletTransaction.class);
        mongoTemplate.getCollection("system_status").deleteMany(new org.bson.Document());
        settingsService.evictCache();
        maintenanceService.evictCache();
    }

    @Test
    void firstVersionComesFromProperties() {
        GameSettings v1 = settingsService.current();

        assertThat(v1.getVersion()).isEqualTo(1);
        assertThat(v1.getPrizes()).isEqualTo(TEST_PRIZES);
        assertThat(v1.getCreatedBy()).isNull();
        assertThat(settingsService.version(null).getVersion()).isEqualTo(1);
    }

    @Test
    void updatingAddsAVersionAndKeepsTheOldOne() {
        settingsService.current();
        GameSettings v2 = settingsService.update(NEW_PRIZES, new BettingLimits(20, 8, 100), new Bonuses(5_000, 500), "admin-1");

        assertThat(v2.getVersion()).isEqualTo(2);
        assertThat(v2.getCreatedBy()).isEqualTo("admin-1");
        assertThat(settingsService.current().getVersion()).isEqualTo(2);
        assertThat(settingsService.version(1).getPrizes()).isEqualTo(TEST_PRIZES);
        assertThat(settingsService.history(1, 20).getContent()).extracting(GameSettings::getVersion).containsExactly(2, 1);
    }

    @Test
    void rejectsUnreasonableCombinations() {
        BettingLimits limits = new BettingLimits(50, 10, 210);
        Bonuses bonuses = new Bonuses(10_000, 1_000);
        // 獎金沒有由高到低
        assertInvalid(new PrizeTable(1_000_000, 20, 500_000, 50_000, 9_600, 640, 640, 40), limits, bonuses);
        // 頭獎保底不比二獎高
        assertInvalid(new PrizeTable(500_000, 20, 500_000, 50_000, 9_600, 640, 320, 40), limits, bonuses);
        // 七獎不比一注的成本（10）高
        assertInvalid(new PrizeTable(1_000_000, 20, 500_000, 50_000, 9_600, 640, 320, 10), limits, bonuses);
        // 複式的號碼數不少於球數（測試環境是 49 球；正式的 30 球時，API 的 @Max(15) 會先擋）
        assertInvalid(TEST_PRIZES, new BettingLimits(50, 49, 210), bonuses);
        assertThat(settingsService.history(1, 20).getTotalElements()).isEqualTo(1);
    }

    @Test
    void anOpenDrawKeepsItsVersionUntilSettled() {
        // 這一期開放時是 version 1
        saveDraw(1);
        String ticketId = bet("u1", SEVENTH);
        // 開獎前後台改了獎金
        settingsService.update(NEW_PRIZES, new BettingLimits(50, 10, 210), new Bonuses(10_000, 1_000), "admin-1");
        markDrawn();

        settlementService.settleNext(SETTLE_TIME).orElseThrow();

        // 還是照 version 1 的七獎 40，不是新的 100
        assertThat(ticketRepository.findById(ticketId).orElseThrow().getPayout()).isEqualTo(40);
    }

    @Test
    void aDrawOpenedAfterTheChangeUsesTheNewPrizes() {
        settingsService.update(NEW_PRIZES, new BettingLimits(50, 10, 210), new Bonuses(10_000, 1_000), "admin-1");
        saveDraw(2);
        String ticketId = bet("u1", SEVENTH);
        markDrawn();

        settlementService.settleNext(SETTLE_TIME).orElseThrow();

        assertThat(ticketRepository.findById(ticketId).orElseThrow().getPayout()).isEqualTo(100);
    }

    @Test
    void bettingLimitsAlsoFollowTheDraw() {
        saveDraw(1);
        settingsService.update(TEST_PRIZES, new BettingLimits(1, 10, 210), new Bonuses(10_000, 1_000), "admin-1");

        // 這一期是 version 1（最多 50 注），新的上限 1 注要下一期才生效
        bet("u1", SEVENTH, SEVENTH);
    }

    @Test
    void maintenanceStopsNewBetsButNotRetries() {
        saveDraw(1);
        PlaceBetRequest req = PlaceBetRequest.single(DRAW_NO, UUID.randomUUID().toString(), List.of(SEVENTH));
        String ticketId = bettingService.place("u1", req, BET_TIME).ticket().id();

        maintenanceService.update(true, "升級中", null, "admin-1");

        assertThatThrownBy(() -> bet("u1", SEVENTH))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.MAINTENANCE);
        // 同一個 idempotencyKey 重送：回原本那張，不算新的注單
        assertThat(bettingService.place("u1", req, BET_TIME).ticket().id()).isEqualTo(ticketId);

        maintenanceService.update(false, null, null, "admin-1");
        bet("u1", SEVENTH);
    }

    @Test
    void bonusesTakeEffectImmediately() {
        settingsService.update(TEST_PRIZES, new BettingLimits(50, 10, 210), new Bonuses(3_000, 1_000), "admin-1");

        assertThat(walletService.getOrOpen("new-user").getBalance()).isEqualTo(3_000);
    }

    private void assertInvalid(PrizeTable prizes, BettingLimits limits, Bonuses bonuses) {
        assertThatThrownBy(() -> settingsService.update(prizes, limits, bonuses, "admin-1"))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.SETTINGS_INVALID);
    }

    @SafeVarargs
    private String bet(String userId, List<Integer>... lines) {
        PlaceBetRequest req = PlaceBetRequest.single(DRAW_NO, UUID.randomUUID().toString(), List.of(lines));
        return bettingService.place(userId, req, BET_TIME).ticket().id();
    }

    private void saveDraw(int settingsVersion) {
        Draw draw = new Draw();
        draw.setDrawNo(DRAW_NO);
        draw.setStatus(DrawStatus.OPEN);
        draw.setOpenAt(DRAW_AT.minusSeconds(300));
        draw.setCloseAt(DRAW_AT.minusSeconds(15));
        draw.setDrawAt(DRAW_AT);
        draw.setSettingsVersion(settingsVersion);
        drawRepository.save(draw);
    }

    private void markDrawn() {
        Draw draw = drawRepository.findByDrawNo(DRAW_NO).orElseThrow();
        draw.setStatus(DrawStatus.DRAWN);
        draw.setNumbers(NUMBERS);
        draw.setSpecialNumber(SPECIAL);
        drawRepository.save(draw);
    }
}
