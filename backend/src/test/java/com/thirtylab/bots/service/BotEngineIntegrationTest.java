package com.thirtylab.bots.service;

import com.thirtylab.account.model.User;
import com.thirtylab.account.service.AuthService;
import com.thirtylab.account.service.UserService;
import com.thirtylab.betting.model.Ticket;
import com.thirtylab.betting.service.BettingService;
import com.thirtylab.bots.dto.BotEvent;
import com.thirtylab.bots.dto.BotStatus;
import com.thirtylab.config.GameProperties;
import com.thirtylab.draw.service.DrawService;
import com.thirtylab.draw.service.DrawSlot;
import com.thirtylab.settings.service.GameSettingsService;
import com.thirtylab.system.service.MaintenanceService;
import com.thirtylab.wallet.model.WalletTransaction;
import com.thirtylab.wallet.model.WalletTransactionType;
import com.thirtylab.wallet.service.DailyBonusService;
import com.thirtylab.wallet.service.WalletService;
import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 用固定種子的 Random 建一個 BotEngine，自己傳時間進去跑一整期（測試環境沒有 BotRunner）。
 */
@SpringBootTest
@ActiveProfiles("test")
class BotEngineIntegrationTest {

    @Autowired private AuthService authService;
    @Autowired private UserService userService;
    @Autowired private WalletService walletService;
    @Autowired private DailyBonusService dailyBonusService;
    @Autowired private BettingService bettingService;
    @Autowired private DrawService drawService;
    @Autowired private GameProperties gameProperties;
    @Autowired private GameSettingsService settingsService;
    @Autowired private MaintenanceService maintenanceService;
    @Autowired private MongoTemplate mongoTemplate;

    private BotEngine engine;
    private DrawSlot slot;
    private Instant opened;
    private Instant beforeClose;

    @BeforeEach
    @AfterEach
    void clean() {
        for (String c : List.of("users", "wallets", "wallet_transactions", "tickets", "draws", "game_settings", "system_status")) {
            mongoTemplate.getCollection(c).deleteMany(new Document());
        }
        settingsService.evictCache();
        maintenanceService.evictCache();
        engine = new BotEngine(authService, userService, walletService, dailyBonusService, bettingService, drawService,
                gameProperties, new Random(42));
        slot = drawService.slotAt(Instant.parse("2026-10-20T03:00:30Z"));
        opened = slot.openAt().plusSeconds(1);
        beforeClose = slot.closeAt().minusSeconds(5);
    }

    @Test
    void createsMarkedAccountsAndReusesExistingOnes() {
        // 舊腳本註冊的帳號：不是 bot、有自己的暱稱
        String oldId = authService.ensureBotAccount("bot_002", "舊的暱稱");
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(oldId)),
                new org.springframework.data.mongodb.core.query.Update().set("bot", false), User.class);

        engine.tick(opened, true, 3);

        List<User> bots = mongoTemplate.find(Query.query(Criteria.where("username").regex("^bot_")), User.class);
        assertThat(bots).extracting(User::getUsername).containsExactlyInAnyOrder("bot_001", "bot_002", "bot_003");
        assertThat(bots).allMatch(User::isBot);
        assertThat(bots).filteredOn(u -> u.getUsername().equals("bot_002")).singleElement()
                .satisfies(u -> {
                    assertThat(u.getId()).isEqualTo(oldId);
                    assertThat(u.getNickname()).isEqualTo("舊的暱稱");
                });
        assertThat(userService.botIds()).hasSize(3);
    }

    @Test
    void botUsernamesAreReservedAndLegacyOnesGetMarked() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> authService.register(
                        new com.thirtylab.account.dto.RegisterRequest("bot_123", "假機器人", "password123")))
                .isInstanceOf(com.thirtylab.common.BusinessException.class)
                .extracting("errorCode").isEqualTo(com.thirtylab.common.ErrorCode.USERNAME_TAKEN);
        // 不是三位數字的就可以
        authService.register(new com.thirtylab.account.dto.RegisterRequest("bot_fan", "機器人迷", "password123"));

        // 舊腳本建的（沒有 bot 標記）
        mongoTemplate.getCollection("users").insertOne(new Document("username", "bot_050").append("nickname", "x"));
        assertThat(authService.markLegacyBots()).isEqualTo(1);
        assertThat(authService.markLegacyBots()).isZero();
        assertThat(mongoTemplate.find(Query.query(Criteria.where("bot").is(true)), User.class))
                .extracting(User::getUsername).containsExactly("bot_050");
    }

    @Test
    void plansADrawAndBetsBeforeClose() {
        engine.tick(opened, true, 10);
        BotStatus planned = engine.status(opened);
        assertThat(planned.currentDraw().drawNo()).isEqualTo(slot.drawNo());
        int willBet = planned.currentDraw().planned();
        assertThat(willBet).isBetween(1, 10);
        assertThat(planned.currentDraw().placed()).isZero();

        engine.tick(beforeClose, true, 10);

        BotStatus done = engine.status(beforeClose);
        assertThat(done.currentDraw().pending()).isZero();
        assertThat(done.currentDraw().placed()).isEqualTo(willBet);
        List<Ticket> tickets = mongoTemplate.find(Query.query(Criteria.where("drawNo").is(slot.drawNo())), Ticket.class);
        assertThat(tickets).hasSize(willBet);
        // 注數照玩家類型（5～30），每注 6 個號碼由小到大、都在範圍內
        assertThat(tickets).allSatisfy(t -> {
            assertThat(t.getLines().size()).isBetween(5, 30);
            assertThat(t.getLines()).allSatisfy(line -> {
                assertThat(line).hasSize(6).isSorted().doesNotHaveDuplicates();
                assertThat(line).allMatch(n -> n >= 1 && n <= gameProperties.maxNumber());
            });
        });
        assertThat(done.currentDraw().lines()).isEqualTo(tickets.stream().mapToLong(t -> t.getLines().size()).sum());
        assertThat(done.events().getFirst().type()).isEqualTo(BotEvent.Type.DRAW_DONE);
    }

    @Test
    void claimsTheDailyBonusOncePerDay() {
        engine.tick(opened, true, 3);
        engine.tick(opened.plusSeconds(1), true, 3);

        long claimed = mongoTemplate.count(Query.query(Criteria.where("type").is(WalletTransactionType.DAILY_BONUS)), WalletTransaction.class);
        assertThat(claimed).isEqualTo(3);
    }

    @Test
    void skipsDisabledBotsAndMaintenance() {
        engine.tick(opened, true, 10);
        int willBet = engine.status(opened).currentDraw().planned();
        // 全部停用 → 這期的都略過
        mongoTemplate.updateMulti(Query.query(Criteria.where("bot").is(true)),
                new org.springframework.data.mongodb.core.query.Update().set("disabled", true), User.class);

        engine.tick(beforeClose, true, 10);

        assertThat(engine.status(beforeClose).currentDraw().skipped()).isEqualTo(willBet);
        assertThat(mongoTemplate.count(new Query(), Ticket.class)).isZero();
    }

    @Test
    void maintenanceSkipsBets() {
        engine.tick(opened, true, 10);
        int willBet = engine.status(opened).currentDraw().planned();
        maintenanceService.update(true, null, null, "admin-1");

        engine.tick(beforeClose, true, 10);

        BotStatus status = engine.status(beforeClose);
        assertThat(status.currentDraw().skipped()).isEqualTo(willBet);
        assertThat(status.events()).anyMatch(e -> e.type() == BotEvent.Type.SKIP_MAINTENANCE);
    }

    @Test
    void stoppingCancelsPendingBets() {
        engine.tick(opened, true, 10);

        engine.tick(opened.plusSeconds(1), false, 10);
        engine.tick(beforeClose, false, 10);

        assertThat(mongoTemplate.count(new Query(), Ticket.class)).isZero();
        BotStatus status = engine.status(beforeClose);
        assertThat(status.currentDraw()).isNull();
        assertThat(status.events().getFirst().type()).isEqualTo(BotEvent.Type.STOPPED);
    }

    @Test
    void shrinkingTheRosterDropsTheirBets() {
        engine.tick(opened, true, 10);

        engine.tick(opened.plusSeconds(1), true, 2);
        engine.tick(beforeClose, true, 2);

        assertThat(engine.status(beforeClose).rosterSize()).isEqualTo(2);
        List<String> usersWhoBet = mongoTemplate.findDistinct(new Query(), "userId", Ticket.class, String.class);
        List<String> firstTwo = List.of(
                authService.ensureBotAccount("bot_001", "x"), authService.ensureBotAccount("bot_002", "x"));
        assertThat(firstTwo).containsAll(usersWhoBet);
    }
}
