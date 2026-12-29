package com.thirtylab.admin.service;

import com.thirtylab.account.service.UserService;
import com.thirtylab.admin.dto.DailyReportResponse;
import com.thirtylab.admin.dto.DrawReportRow;
import com.thirtylab.betting.dto.DrawTicketStat;
import com.thirtylab.betting.service.TicketStatsService;
import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.common.Limited;
import com.thirtylab.common.PageResult;
import com.thirtylab.draw.model.Draw;
import com.thirtylab.draw.service.DrawService;
import com.thirtylab.wallet.dto.DailyAmount;
import com.thirtylab.wallet.model.WalletTransactionType;
import com.thirtylab.wallet.service.WalletStatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 報表：每日報表（儀表板的趨勢圖也用這裡）、每期報表。
 * 跟儀表板一樣：金額看積分流水的時間，注單數 / 注數 / 下注人數看注單的下注時間。
 */
@Service
@RequiredArgsConstructor
public class AdminReportService {

    /** 每日報表最多幾天 */
    static final int MAX_DAILY_DAYS = 366;
    /** 每期報表最多幾天（一天 288 期，31 天約 9,000 期） */
    static final int MAX_DRAW_DAYS = 31;

    private final WalletStatsService walletStatsService;
    private final TicketStatsService ticketStatsService;
    private final UserService userService;
    private final DrawService drawService;

    /** 每天一筆（first ～ last，含頭尾），沒有資料的天數字是 0 */
    public List<DailyReportResponse.Day> dailyRows(LocalDate first, LocalDate last, ZoneId zone) {
        return dailyRows(first, last, zone, false);
    }

    /** excludeBots：不算機器人的流水、注單、註冊 */
    public List<DailyReportResponse.Day> dailyRows(LocalDate first, LocalDate last, ZoneId zone, boolean excludeBots) {
        List<String> exclude = excludeBots ? userService.botIds() : List.of();
        Instant from = first.atStartOfDay(zone).toInstant();
        Instant to = last.plusDays(1).atStartOfDay(zone).toInstant();

        Map<String, Map<WalletTransactionType, Long>> amounts = new HashMap<>();
        for (DailyAmount a : walletStatsService.dailySumsByType(from, to, zone, exclude)) {
            amounts.computeIfAbsent(a.date(), d -> new HashMap<>()).put(a.type(), a.amount());
        }
        Map<String, TicketStatsService.DailyTickets> tickets = ticketStatsService.daily(from, to, zone, exclude).stream()
                .collect(Collectors.toMap(TicketStatsService.DailyTickets::date, Function.identity()));
        Map<String, Long> registrations = userService.dailyRegistrations(from, to, zone, excludeBots);

        List<DailyReportResponse.Day> days = new ArrayList<>();
        for (LocalDate date = first; !date.isAfter(last); date = date.plusDays(1)) {
            String key = date.toString();
            Map<WalletTransactionType, Long> a = amounts.getOrDefault(key, Map.of());
            long bet = -a.getOrDefault(WalletTransactionType.BET, 0L);
            long payout = a.getOrDefault(WalletTransactionType.PAYOUT, 0L);
            TicketStatsService.DailyTickets t = tickets.get(key);
            days.add(new DailyReportResponse.Day(key, bet, payout, bet - payout, AdminDashboardService.ratio(payout, bet),
                    a.getOrDefault(WalletTransactionType.SIGNUP_BONUS, 0L),
                    a.getOrDefault(WalletTransactionType.DAILY_BONUS, 0L),
                    a.getOrDefault(WalletTransactionType.ADJUSTMENT, 0L),
                    registrations.getOrDefault(key, 0L),
                    t == null ? 0 : t.bettors(), t == null ? 0 : t.tickets(), t == null ? 0 : t.lines()));
        }
        return days;
    }

    public DailyReportResponse daily(LocalDate first, LocalDate last, ZoneId zone) {
        return daily(first, last, zone, false);
    }

    public DailyReportResponse daily(LocalDate first, LocalDate last, ZoneId zone, boolean excludeBots) {
        requireRange(first, last, MAX_DAILY_DAYS);
        List<DailyReportResponse.Day> days = dailyRows(first, last, zone, excludeBots);
        long bet = days.stream().mapToLong(DailyReportResponse.Day::betAmount).sum();
        long payout = days.stream().mapToLong(DailyReportResponse.Day::payout).sum();
        // 整段的下注人數要去重，不能把每天的加起來（同一個人連續兩天下注只算一次）
        long bettors = ticketStatsService.stats(first.atStartOfDay(zone).toInstant(),
                last.plusDays(1).atStartOfDay(zone).toInstant(), excludeBots ? userService.botIds() : List.of()).bettors();
        var totals = new DailyReportResponse.Totals(bet, payout, bet - payout, AdminDashboardService.ratio(payout, bet),
                days.stream().mapToLong(DailyReportResponse.Day::signupBonus).sum(),
                days.stream().mapToLong(DailyReportResponse.Day::dailyBonus).sum(),
                days.stream().mapToLong(DailyReportResponse.Day::adjustment).sum(),
                days.stream().mapToLong(DailyReportResponse.Day::newUsers).sum(),
                bettors,
                days.stream().mapToLong(DailyReportResponse.Day::tickets).sum(),
                days.stream().mapToLong(DailyReportResponse.Day::lines).sum());
        return new DailyReportResponse(zone.getId(), first, last, days, totals);
    }

    /** 開獎時間在 first 0 點 ～ last 隔天 0 點（zone）之間的期，由舊到新 */
    public PageResult<DrawReportRow> draws(LocalDate first, LocalDate last, ZoneId zone, int page, int size) {
        requireRange(first, last, MAX_DRAW_DAYS);
        Page<Draw> draws = drawService.between(first.atStartOfDay(zone).toInstant(),
                last.plusDays(1).atStartOfDay(zone).toInstant(), page, size);
        Map<String, DrawTicketStat> stats = ticketStatsService.statsByDraw(draws.getContent().stream().map(Draw::getDrawNo).toList());
        return PageResult.of(draws.map(d -> DrawReportRow.of(d, stats.get(d.getDrawNo()))));
    }

    public Limited<DrawReportRow> exportDraws(LocalDate first, LocalDate last, ZoneId zone, int limit) {
        requireRange(first, last, MAX_DRAW_DAYS);
        Limited<Draw> draws = drawService.exportBetween(first.atStartOfDay(zone).toInstant(),
                last.plusDays(1).atStartOfDay(zone).toInstant(), limit);
        Map<String, DrawTicketStat> stats = ticketStatsService.statsByDraw(draws.rows().stream().map(Draw::getDrawNo).toList());
        return new Limited<>(draws.rows().stream().map(d -> DrawReportRow.of(d, stats.get(d.getDrawNo()))).toList(), draws.total());
    }

    /** from 不能晚於 to、最多 maxDays 天，否則 40000 */
    static void requireRange(LocalDate first, LocalDate last, int maxDays) {
        if (last.isBefore(first) || ChronoUnit.DAYS.between(first, last) + 1 > maxDays) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "日期區間要在 1～" + maxDays + " 天之間");
        }
    }
}
