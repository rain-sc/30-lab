package com.thirtylab.admin.service;

import com.thirtylab.account.service.UserService;
import com.thirtylab.admin.dto.DashboardSummaryResponse;
import com.thirtylab.admin.dto.DashboardTrendResponse;
import com.thirtylab.betting.dto.TicketStats;
import com.thirtylab.betting.service.TicketStatsService;
import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.settlement.service.SettlementService;
import com.thirtylab.wallet.dto.DailyAmount;
import com.thirtylab.wallet.model.WalletTransactionType;
import com.thirtylab.wallet.service.WalletStatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 後台儀表板：組合錢包、注單、帳戶、結算模組的統計（各模組只透過自己的 Service 提供資料）。
 *
 * <p>投注額、派彩、獎勵都看「積分流水」的時間；注單數、玩法、下注人數看「注單」的下注時間。兩者幾乎同時寫入，數字會一致。
 */
@Service
@RequiredArgsConstructor
public class AdminDashboardService {

    static final Duration MAX_RANGE = Duration.ofDays(366);
    static final int MAX_TREND_DAYS = 90;

    private final WalletStatsService walletStatsService;
    private final TicketStatsService ticketStatsService;
    private final UserService userService;
    private final SettlementService settlementService;

    public DashboardSummaryResponse summary(Instant from, Instant to, Instant now) {
        if (!from.isBefore(to) || Duration.between(from, to).compareTo(MAX_RANGE) > 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
        Map<WalletTransactionType, Long> sums = walletStatsService.sumByType(from, to);
        long bet = -sums.get(WalletTransactionType.BET);
        long payout = sums.get(WalletTransactionType.PAYOUT);
        TicketStats tickets = ticketStatsService.stats(from, to);

        return new DashboardSummaryResponse(from, to,
                bet, payout, bet - payout, ratio(payout, bet),
                sums.get(WalletTransactionType.SIGNUP_BONUS), sums.get(WalletTransactionType.DAILY_BONUS),
                sums.get(WalletTransactionType.ADJUSTMENT),
                userService.countRegistered(from, to),
                tickets.bettors(), tickets.tickets(), tickets.lines(), tickets.betTypes(),
                settlementService.currentJackpot(now));
    }

    /** 最近 days 天（含今天），依 zone 分天；days 超出 1～90 會被夾到範圍內 */
    public DashboardTrendResponse trend(int days, ZoneId zone, Instant now) {
        int n = Math.clamp(days, 1, MAX_TREND_DAYS);
        LocalDate today = LocalDate.ofInstant(now, zone);
        LocalDate first = today.minusDays(n - 1L);
        Instant from = first.atStartOfDay(zone).toInstant();
        Instant to = today.plusDays(1).atStartOfDay(zone).toInstant();

        Map<String, Map<WalletTransactionType, Long>> amounts = new HashMap<>();
        for (DailyAmount a : walletStatsService.dailySumsByType(from, to, zone)) {
            amounts.computeIfAbsent(a.date(), d -> new HashMap<>()).put(a.type(), a.amount());
        }
        Map<String, TicketStatsService.DailyTickets> tickets = ticketStatsService.daily(from, to, zone).stream()
                .collect(Collectors.toMap(TicketStatsService.DailyTickets::date, Function.identity()));
        Map<String, Long> registrations = userService.dailyRegistrations(from, to, zone);

        List<DashboardTrendResponse.Day> result = new ArrayList<>(n);
        for (LocalDate date = first; !date.isAfter(today); date = date.plusDays(1)) {
            String key = date.toString();
            Map<WalletTransactionType, Long> a = amounts.getOrDefault(key, Map.of());
            long bet = -a.getOrDefault(WalletTransactionType.BET, 0L);
            long payout = a.getOrDefault(WalletTransactionType.PAYOUT, 0L);
            long bonus = a.getOrDefault(WalletTransactionType.SIGNUP_BONUS, 0L) + a.getOrDefault(WalletTransactionType.DAILY_BONUS, 0L);
            TicketStatsService.DailyTickets t = tickets.get(key);
            result.add(new DashboardTrendResponse.Day(key, bet, payout, bet - payout, bonus,
                    registrations.getOrDefault(key, 0L),
                    t == null ? 0 : t.bettors(), t == null ? 0 : t.tickets()));
        }
        return new DashboardTrendResponse(zone.getId(), result);
    }

    /** 回收率，四捨五入到小數 4 位；分母是 0 時沒有意義，回 null */
    static Double ratio(long payout, long bet) {
        return bet == 0 ? null : Math.round(payout * 10000.0 / bet) / 10000.0;
    }
}
