package com.thirtylab.admin.service;

import com.thirtylab.admin.dto.DashboardSummaryResponse;
import com.thirtylab.admin.dto.DashboardTrendResponse;
import com.thirtylab.betting.dto.TicketStats.BetTypeStat;
import com.thirtylab.betting.model.BetType;
import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 資料直接用 Document 寫進集合：繞過 @CreatedDate，才能把時間固定在想要的值。
 * 時間點：台北是 UTC+8，UTC 12-28 17:00 在台北已經是 12-29 01:00。
 */
@SpringBootTest
@ActiveProfiles("test")
class AdminDashboardServiceIntegrationTest {

    private static final ZoneId TAIPEI = ZoneId.of("Asia/Taipei");
    private static final Instant DEC28_UTC_10 = Instant.parse("2026-12-28T10:00:00Z");   // 台北 12-28 18:00
    private static final Instant DEC28_UTC_17 = Instant.parse("2026-12-28T17:00:00Z");   // 台北 12-29 01:00
    private static final Instant NOW = Instant.parse("2026-12-29T10:00:00Z");            // 台北 12-29 18:00

    @Autowired
    private AdminDashboardService dashboardService;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private AdminReportService reportService;

    @BeforeEach
    void setUp() {
        for (String c : List.of("users", "wallet_transactions", "tickets")) {
            mongoTemplate.getCollection(c).deleteMany(new Document());
        }
        user("u1", DEC28_UTC_10);
        user("u2", DEC28_UTC_17);
        tx("u1", "SIGNUP_BONUS", 10000, DEC28_UTC_10);
        tx("u2", "SIGNUP_BONUS", 10000, DEC28_UTC_17);
        tx("u1", "DAILY_BONUS", 1000, DEC28_UTC_10);
        // u1：12-28（台北）下 2 張；u2：12-29（台北）下 1 張複式
        tx("u1", "BET", -100, DEC28_UTC_10);
        tx("u1", "BET", -50, DEC28_UTC_10);
        tx("u2", "BET", -60, DEC28_UTC_17);
        tx("u1", "PAYOUT", 80, DEC28_UTC_17);
        ticket("u1", "SINGLE", 10, DEC28_UTC_10);
        ticket("u1", "SINGLE", 5, DEC28_UTC_10);
        ticket("u2", "MULTIPLE", 6, DEC28_UTC_17);
    }

    @Test
    void summaryAddsUpTheRange() {
        DashboardSummaryResponse s = dashboardService.summary(
                Instant.parse("2026-12-28T00:00:00Z"), Instant.parse("2026-12-29T00:00:00Z"), NOW);

        assertThat(s.betAmount()).isEqualTo(210);
        assertThat(s.payout()).isEqualTo(80);
        assertThat(s.profit()).isEqualTo(130);
        assertThat(s.payoutRatio()).isEqualTo(0.381);   // 80 / 210 = 0.38095…
        assertThat(s.signupBonus()).isEqualTo(20000);
        assertThat(s.dailyBonus()).isEqualTo(1000);
        assertThat(s.newUsers()).isEqualTo(2);
        assertThat(s.bettors()).isEqualTo(2);
        assertThat(s.tickets()).isEqualTo(3);
        assertThat(s.lines()).isEqualTo(21);
        assertThat(s.betTypes()).extracting(BetTypeStat::betType)
                .containsExactly(BetType.SINGLE, BetType.MULTIPLE, BetType.BANKER);
        assertThat(s.betTypes().get(0)).isEqualTo(new BetTypeStat(BetType.SINGLE, 2, 15, 150));
        assertThat(s.betTypes().get(2)).isEqualTo(new BetTypeStat(BetType.BANKER, 0, 0, 0));
        assertThat(s.jackpot()).isNotNull();
    }

    @Test
    void summaryRangeExcludesTo() {
        DashboardSummaryResponse s = dashboardService.summary(DEC28_UTC_10, DEC28_UTC_17, NOW);

        assertThat(s.betAmount()).isEqualTo(150);
        assertThat(s.payout()).isZero();
        assertThat(s.newUsers()).isEqualTo(1);
    }

    @Test
    void emptyRangeHasNoRatio() {
        DashboardSummaryResponse s = dashboardService.summary(
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-01-02T00:00:00Z"), NOW);

        assertThat(s.betAmount()).isZero();
        assertThat(s.payoutRatio()).isNull();
    }

    @Test
    void rejectsBadRange() {
        assertThatThrownBy(() -> dashboardService.summary(NOW, NOW, NOW))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.BAD_REQUEST);
        assertThatThrownBy(() -> dashboardService.summary(NOW.minusSeconds(86400L * 400), NOW, NOW))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.BAD_REQUEST);
    }

    @Test
    void trendSplitsDaysByTimeZone() {
        DashboardTrendResponse trend = dashboardService.trend(3, TAIPEI, NOW);

        assertThat(trend.timezone()).isEqualTo("Asia/Taipei");
        assertThat(trend.days()).extracting(DashboardTrendResponse.Day::date)
                .containsExactly("2026-12-27", "2026-12-28", "2026-12-29");
        assertThat(trend.days().get(0)).isEqualTo(new DashboardTrendResponse.Day("2026-12-27", 0, 0, 0, 0, 0, 0, 0));
        assertThat(trend.days().get(1)).isEqualTo(new DashboardTrendResponse.Day("2026-12-28", 150, 0, 150, 11000, 1, 1, 2));
        assertThat(trend.days().get(2)).isEqualTo(new DashboardTrendResponse.Day("2026-12-29", 60, 80, -20, 10000, 1, 1, 1));
    }

    @Test
    void trendInUtcPutsEverythingOnTheSameDay() {
        DashboardTrendResponse trend = dashboardService.trend(2, ZoneId.of("UTC"), NOW);

        DashboardTrendResponse.Day dec28 = trend.days().get(0);
        assertThat(dec28.date()).isEqualTo("2026-12-28");
        assertThat(dec28.betAmount()).isEqualTo(210);
        assertThat(dec28.bettors()).isEqualTo(2);
        assertThat(trend.days().get(1).tickets()).isZero();
    }

    @Test
    void trendDaysAreClamped() {
        assertThat(dashboardService.trend(0, TAIPEI, NOW).days()).hasSize(1);
        assertThat(dashboardService.trend(1000, TAIPEI, NOW).days()).hasSize(90);
    }

    @Test
    void dailyReportHasEveryFieldAndDistinctBettorsInTotals() {
        // u1 在 12-29（台北）再下一張：u1 兩天都有下注，整段的下注人數還是 2 不是 3
        tx("u1", "BET", -30, DEC28_UTC_17);
        ticket("u1", "SINGLE", 3, DEC28_UTC_17);
        tx("u2", "ADJUSTMENT", 500, DEC28_UTC_17);

        var report = reportService.daily(java.time.LocalDate.parse("2026-12-28"), java.time.LocalDate.parse("2026-12-29"), TAIPEI);

        assertThat(report.days()).extracting(d -> d.date()).containsExactly("2026-12-28", "2026-12-29");
        var dec29 = report.days().get(1);
        assertThat(dec29.betAmount()).isEqualTo(90);
        assertThat(dec29.adjustment()).isEqualTo(500);
        assertThat(dec29.bettors()).isEqualTo(2);
        assertThat(dec29.lines()).isEqualTo(9);
        assertThat(report.days().get(0).bettors()).isEqualTo(1);
        assertThat(report.totals().bettors()).isEqualTo(2);
        assertThat(report.totals().betAmount()).isEqualTo(240);
        assertThat(report.totals().lines()).isEqualTo(24);
        assertThat(report.totals().signupBonus()).isEqualTo(20000);
    }

    @Test
    void excludingBotsDropsTheirTransactionsTicketsAndSignups() {
        mongoTemplate.getCollection("users").updateOne(new Document("_id", "u2"), new Document("$set", new Document("bot", true)));
        Instant from = Instant.parse("2026-12-28T00:00:00Z");
        Instant to = Instant.parse("2026-12-29T00:00:00Z");

        DashboardSummaryResponse all = dashboardService.summary(from, to, NOW, false);
        DashboardSummaryResponse humans = dashboardService.summary(from, to, NOW, true);

        assertThat(all.betAmount()).isEqualTo(210);
        assertThat(humans.betAmount()).isEqualTo(150);   // 少了 u2 的 60
        assertThat(humans.bettors()).isEqualTo(1);
        assertThat(humans.newUsers()).isEqualTo(1);
        assertThat(humans.signupBonus()).isEqualTo(10000);
        var report = reportService.daily(java.time.LocalDate.parse("2026-12-28"), java.time.LocalDate.parse("2026-12-29"), TAIPEI, true);
        assertThat(report.totals().betAmount()).isEqualTo(150);
        assertThat(report.totals().bettors()).isEqualTo(1);
    }

    @Test
    void reportRangesAreLimited() {
        var day = java.time.LocalDate.parse("2026-12-29");
        assertThatThrownBy(() -> reportService.daily(day, day.minusDays(1), TAIPEI))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.BAD_REQUEST);
        assertThatThrownBy(() -> reportService.daily(day.minusDays(366), day, TAIPEI))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.BAD_REQUEST);
        assertThat(reportService.daily(day.minusDays(365), day, TAIPEI).days()).hasSize(366);
        assertThatThrownBy(() -> reportService.draws(day.minusDays(31), day, TAIPEI, 1, 20))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.BAD_REQUEST);
    }

    private void user(String id, Instant at) {
        mongoTemplate.getCollection("users").insertOne(new Document("_id", id)
                .append("username", id).append("nickname", id).append("createdAt", Date.from(at)));
    }

    private void tx(String userId, String type, long amount, Instant at) {
        mongoTemplate.getCollection("wallet_transactions").insertOne(new Document()
                .append("userId", userId).append("type", type).append("amount", amount)
                .append("refId", type + "-" + userId + "-" + amount + "-" + at).append("createdAt", Date.from(at)));
    }

    private void ticket(String userId, String betType, int lineCount, Instant at) {
        List<List<Integer>> lines = java.util.stream.IntStream.range(0, lineCount)
                .mapToObj(i -> List.of(1, 2, 3, 4, 5, 6 + i)).toList();
        mongoTemplate.getCollection("tickets").insertOne(new Document()
                .append("userId", userId).append("drawNo", "20261228-0001").append("betType", betType)
                .append("lines", lines).append("cost", lineCount * 10L).append("status", "PENDING")
                .append("payout", 0L).append("idempotencyKey", userId + "-" + at + "-" + lineCount)
                .append("createdAt", Date.from(at)));
    }
}
