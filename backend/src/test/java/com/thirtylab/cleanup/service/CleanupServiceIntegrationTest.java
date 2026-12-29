package com.thirtylab.cleanup.service;

import com.thirtylab.admin.dto.DailyReportResponse;
import com.thirtylab.admin.dto.DashboardSummaryResponse;
import com.thirtylab.admin.service.AdminDashboardService;
import com.thirtylab.admin.service.AdminReportService;
import com.thirtylab.betting.service.TicketArchiveService;
import com.thirtylab.cleanup.dto.DbUsage;
import com.thirtylab.cleanup.model.CleanupConfig;
import com.thirtylab.cleanup.model.CleanupRun;
import com.thirtylab.wallet.service.WalletArchiveService;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 清理的重點：清掉機器人的舊資料之後，儀表板和每日報表的數字要跟清理前一模一樣（摘要補回來）。
 * 清理用的是真的現在時間（保留 14 天），所以資料放在「現在 - 20 天」這種相對時間。
 */
@SpringBootTest
@ActiveProfiles("test")
class CleanupServiceIntegrationTest {

    private static final ZoneId TAIPEI = ZoneId.of("Asia/Taipei");
    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.HOURS);
    /** 20 天前的 15:10 UTC（台北已經是隔天 23:10）、15:40、16:20（台北隔天 00:20，跨日） */
    private static final Instant OLD_A = NOW.minus(Duration.ofDays(20)).truncatedTo(ChronoUnit.DAYS).plus(Duration.ofMinutes(15 * 60 + 10));
    private static final Instant OLD_B = OLD_A.plus(Duration.ofMinutes(30));
    private static final Instant OLD_C = OLD_A.plus(Duration.ofMinutes(70));
    private static final Instant RECENT = NOW.minus(Duration.ofDays(1));

    @Autowired
    private CleanupService cleanupService;
    @Autowired
    private TicketArchiveService ticketArchiveService;
    @Autowired
    private WalletArchiveService walletArchiveService;
    @Autowired
    private AdminReportService reportService;
    @Autowired
    private AdminDashboardService dashboardService;
    @Autowired
    private MongoTemplate mongoTemplate;

    private final AtomicInteger seq = new AtomicInteger();

    @BeforeEach
    void setUp() {
        for (String c : List.of("users", "wallet_transactions", "tickets", TicketArchiveService.ROLLUPS,
                WalletArchiveService.ROLLUPS, "cleanup_config")) {
            mongoTemplate.getCollection(c).deleteMany(new Document());
        }
        user("h1", false);
        user("b1", true);
        user("b2", true);

        // 機器人的舊資料：會被清掉
        ticket("b1", "SINGLE", 3, "LOST", 0, OLD_A);
        ticket("b1", "MULTIPLE", 7, "PAID", 200, OLD_B);
        ticket("b2", "BANKER", 4, "LOST", 0, OLD_C);
        ticket("b2", "SINGLE", 1, "WON", 50, OLD_C);
        tx("b1", "BET", -30, OLD_A);
        tx("b1", "BET", -70, OLD_B);
        tx("b1", "PAYOUT", 200, OLD_C);
        tx("b2", "BET", -50, OLD_C);
        // 機器人的舊資料：留著（簽到流水、還沒結算的注單）
        tx("b1", "DAILY_BONUS", 100, OLD_A);
        ticket("b2", "SINGLE", 2, "PENDING", 0, OLD_A);
        // 真人的舊資料：一律留著
        ticket("h1", "SINGLE", 5, "LOST", 0, OLD_A);
        tx("h1", "BET", -50, OLD_A);
        // 最近的資料：留著
        ticket("b1", "SINGLE", 2, "LOST", 0, RECENT);
        tx("b1", "BET", -20, RECENT);
        ticket("h1", "SINGLE", 1, "LOST", 0, RECENT);
    }

    @Test
    void purgeKeepsReportsAndDashboardTheSame() {
        Snapshot before = snapshot();
        assertThat(cleanupService.preview(cleanupService.config(), Instant.now()))
                .extracting(CleanupService.Preview::tickets, CleanupService.Preview::transactions)
                .containsExactly(4L, 4L);

        CleanupRun run = cleanupService.runNow(CleanupRun.Trigger.MANUAL, "admin");

        assertThat(run.tickets()).isEqualTo(4);
        assertThat(run.transactions()).isEqualTo(4);
        assertThat(run.error()).isNull();
        assertThat(run.by()).isEqualTo("admin");
        assertThat(mongoTemplate.getCollection("tickets").countDocuments()).isEqualTo(4);   // PENDING、真人、2 張最近的
        assertThat(mongoTemplate.getCollection("wallet_transactions").countDocuments()).isEqualTo(3);
        assertThat(snapshot()).isEqualTo(before);
        assertThat(cleanupService.config().getLastRun()).isEqualTo(run);

        // 再跑一次：沒東西可清，數字還是一樣（摘要不會重複加）
        assertThat(cleanupService.runNow(CleanupRun.Trigger.AUTO, null).tickets()).isZero();
        assertThat(snapshot()).isEqualTo(before);
    }

    @Test
    void purgingTheSameHourTwiceAddsUpTheRollup() {
        Snapshot before = snapshot();
        List<String> bots = List.of("b1", "b2");
        Instant middle = OLD_A.plus(Duration.ofMinutes(20));   // 只清到 OLD_A，OLD_B 同一小時留到下一次

        assertThat(ticketArchiveService.purge(bots, middle)).isEqualTo(1);
        assertThat(walletArchiveService.purge(bots, middle)).isEqualTo(1);
        assertThat(snapshot()).isEqualTo(before);

        assertThat(ticketArchiveService.purge(bots, NOW.minus(Duration.ofDays(14)))).isEqualTo(3);
        assertThat(walletArchiveService.purge(bots, NOW.minus(Duration.ofDays(14)))).isEqualTo(3);
        assertThat(snapshot()).isEqualTo(before);
        assertThat(mongoTemplate.getCollection(TicketArchiveService.ROLLUPS).countDocuments()).isEqualTo(2);   // 15:00、16:00
    }

    @Test
    void excludingBotsIgnoresTheRollups() {
        cleanupService.runNow(CleanupRun.Trigger.MANUAL, null);

        DashboardSummaryResponse humans = dashboardService.summary(OLD_A.minus(Duration.ofDays(1)), NOW, NOW, true);
        assertThat(humans.betAmount()).isEqualTo(50);
        assertThat(humans.tickets()).isEqualTo(2);
        assertThat(humans.bettors()).isEqualTo(1);
    }

    @Test
    void configHasDefaultsAndIsClamped() {
        CleanupConfig defaults = cleanupService.config();
        assertThat(defaults.isAutoEnabled()).isTrue();
        assertThat(defaults.getRetentionDays()).isEqualTo(14);
        assertThat(defaults.getThresholdPercent()).isEqualTo(80);
        assertThat(defaults.getQuotaMb()).isEqualTo(512);

        CleanupConfig updated = cleanupService.update(false, 1, 99, 1, "a1");
        assertThat(updated.isAutoEnabled()).isFalse();
        assertThat(updated.getRetentionDays()).isEqualTo(CleanupConfig.MIN_RETENTION_DAYS);
        assertThat(updated.getThresholdPercent()).isEqualTo(CleanupConfig.MAX_THRESHOLD);
        assertThat(updated.getQuotaMb()).isEqualTo(CleanupConfig.MIN_QUOTA_MB);
        assertThat(updated.getUpdatedBy()).isEqualTo("a1");
    }

    @Test
    void autoCheckOnlyCleansAboveTheThreshold() {
        cleanupService.autoCheck();   // 測試資料庫很小，遠低於 512 MB 的 80%
        assertThat(mongoTemplate.getCollection("tickets").countDocuments()).isEqualTo(8);

        // 容量設成 100 MB、門檻 50%：還是不到；直接看 usage 的算法
        DbUsage usage = cleanupService.usage(cleanupService.update(true, 14, 50, 100, null));
        assertThat(usage.usedBytes()).isEqualTo(usage.dataSize() + usage.indexSize());
        assertThat(usage.quotaBytes()).isEqualTo(100L * 1024 * 1024);
        assertThat(usage.collections()).extracting(DbUsage.CollectionUsage::name).contains("tickets");
    }

    /** 清理前後要一樣的數字：每日報表（全部 / 排除機器人）和儀表板總覽 */
    private record Snapshot(DailyReportResponse all, DailyReportResponse humans, DashboardSummaryResponse summary) {
    }

    private Snapshot snapshot() {
        LocalDate first = LocalDate.ofInstant(OLD_A, TAIPEI).minusDays(1);
        LocalDate last = LocalDate.ofInstant(NOW, TAIPEI);
        Instant from = first.atStartOfDay(TAIPEI).toInstant();
        DashboardSummaryResponse summary = dashboardService.summary(from, NOW.plus(Duration.ofHours(1)), NOW);
        // 彩池跟清理無關，而且會隨時間變；比對時拿掉
        summary = new DashboardSummaryResponse(summary.from(), summary.to(), summary.betAmount(), summary.payout(), summary.profit(),
                summary.payoutRatio(), summary.signupBonus(), summary.dailyBonus(), summary.adjustment(), summary.newUsers(),
                summary.bettors(), summary.tickets(), summary.lines(), summary.betTypes(), null);
        return new Snapshot(reportService.daily(first, last, TAIPEI), reportService.daily(first, last, TAIPEI, true), summary);
    }

    private void user(String id, boolean bot) {
        mongoTemplate.getCollection("users").insertOne(new Document("_id", id)
                .append("username", id).append("nickname", id).append("bot", bot)
                .append("createdAt", Date.from(OLD_A.minus(Duration.ofDays(5)))));
    }

    private void tx(String userId, String type, long amount, Instant at) {
        mongoTemplate.getCollection("wallet_transactions").insertOne(new Document()
                .append("userId", userId).append("type", type).append("amount", amount)
                .append("refId", type + "-" + seq.incrementAndGet()).append("createdAt", Date.from(at)));
    }

    private void ticket(String userId, String betType, int lineCount, String status, long payout, Instant at) {
        List<List<Integer>> lines = IntStream.range(0, lineCount).mapToObj(i -> List.of(1, 2, 3, 4, 5, 6 + i)).toList();
        mongoTemplate.getCollection("tickets").insertOne(new Document()
                .append("userId", userId).append("drawNo", "D-" + at).append("betType", betType)
                .append("lines", lines).append("cost", lineCount * 10L).append("status", status)
                .append("payout", payout).append("idempotencyKey", "k-" + seq.incrementAndGet())
                .append("createdAt", Date.from(at)));
    }
}
