package com.thirtylab.bots.service;

import com.thirtylab.account.model.User;
import com.thirtylab.account.service.AuthService;
import com.thirtylab.account.service.UserService;
import com.thirtylab.betting.dto.PlaceBetRequest;
import com.thirtylab.betting.model.BetType;
import com.thirtylab.betting.model.Ticket;
import com.thirtylab.betting.service.BettingService;
import com.thirtylab.bots.dto.BotEvent;
import com.thirtylab.bots.dto.BotStatus;
import com.thirtylab.config.GameProperties;
import com.thirtylab.draw.service.DrawService;
import com.thirtylab.draw.service.DrawSlot;
import com.thirtylab.settings.model.BettingLimits;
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
        // 每注 6 個號碼由小到大、都在範圍內（單式 5～30 注；複式、膽拖依組合，膽 4 個時最少 3 注）
        assertThat(tickets).allSatisfy(t -> {
            assertThat(t.getLines().size()).isBetween(3, 210);
            assertThat(t.getLines()).allSatisfy(line -> {
                assertThat(line).hasSize(6).isSorted().doesNotHaveDuplicates();
                assertThat(line).allMatch(n -> n >= 1 && n <= gameProperties.maxNumber());
            });
        });
        assertThat(done.currentDraw().lines()).isEqualTo(tickets.stream().mapToLong(t -> t.getLines().size()).sum());
        assertThat(done.events().getFirst().type()).isEqualTo(BotEvent.Type.DRAW_DONE);
    }

    @Test
    void multiplePicksTheBiggestComboThatFits() {
        BotProfile profile = BotProfile.of(1, gameProperties.maxNumber());
        BettingLimits limits = new BettingLimits(50, 10, 210);

        assertThat(engine.multiple("D", "k", profile, 30, 1000, limits).numbers()).hasSize(8);    // C(8,6)=28 ≤ 30 < C(9,6)=84
        assertThat(engine.multiple("D", "k", profile, 5, 1000, limits).numbers()).hasSize(7);     // 最小就是 7 個號碼
        assertThat(engine.multiple("D", "k", profile, 1000, 1000, limits).numbers()).hasSize(10); // 上限
        assertThat(engine.multiple("D", "k", profile, 1000, 83, limits).numbers()).hasSize(8);    // 積分只夠 83 注
        assertThat(engine.multiple("D", "k", profile, 30, 6, limits)).isNull();                    // 7 注都下不起
        PlaceBetRequest req = engine.multiple("D", "k", profile, 30, 1000, limits);
        assertThat(req.betType()).isEqualTo(BetType.MULTIPLE);
        assertThat(req.numbers()).isSorted().doesNotHaveDuplicates().allMatch(n -> n >= 1 && n <= gameProperties.maxNumber());
    }

    @Test
    void bankerStaysWithinWantedBalanceAndLimit() {
        BettingLimits limits = new BettingLimits(50, 10, 60);
        for (int i = 1; i <= 300; i++) {
            BotProfile profile = BotProfile.of(i % 100 + 1, gameProperties.maxNumber());
            int wanted = 1 + i % 40;
            long affordable = i % 7 == 0 ? 2 : 500;
            PlaceBetRequest req = engine.banker("D", "k", profile, wanted, affordable, limits);
            if (req == null) {
                assertThat(affordable).isLessThan(7);   // 只有積分不夠最小的組合時才放棄
                continue;
            }
            int b = req.bankers().size();
            long lines = BotEngine.choose(req.legs().size(), 6 - b);
            long smallest = 7 - b;
            assertThat(b).isBetween(1, 4);
            assertThat(b + req.legs().size()).isGreaterThanOrEqualTo(7);
            assertThat(lines).isLessThanOrEqualTo(Math.min(affordable, 60)).isLessThanOrEqualTo(Math.max(wanted, smallest));
            assertThat(req.bankers()).isSorted().doesNotContainAnyElementsOf(req.legs());
            assertThat(req.legs()).isSorted().doesNotHaveDuplicates();
        }
    }

    @Test
    void betsAllThreeTypesOverManyDraws() {
        // 固定種子跑很多次抽玩法：三種都要出現，而且都下得成功（BettingService 會檢查組合和上限）
        java.util.Set<BetType> seen = java.util.EnumSet.noneOf(BetType.class);
        for (int i = 0; i < 6 && seen.size() < 3; i++) {
            engine = new BotEngine(authService, userService, walletService, dailyBonusService, bettingService, drawService,
                    gameProperties, new Random(100 + i));
            engine.tick(opened, true, 30);
            engine.tick(beforeClose, true, 30);
            mongoTemplate.find(Query.query(Criteria.where("drawNo").is(slot.drawNo())), Ticket.class)
                    .forEach(t -> seen.add(t.getBetType()));
            assertThat(engine.status(beforeClose).currentDraw().failed()).isZero();
            mongoTemplate.remove(new Query(), Ticket.class);   // 每輪用新的 engine（新種子）重新規劃同一期
        }
        assertThat(seen).containsExactlyInAnyOrder(BetType.SINGLE, BetType.MULTIPLE, BetType.BANKER);
        assertThat(engine.status(beforeClose).events()).anyMatch(e -> e.type() == BotEvent.Type.BET && e.betType() != null);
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
