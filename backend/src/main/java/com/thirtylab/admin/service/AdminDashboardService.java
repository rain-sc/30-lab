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
    private final AdminReportService reportService;

    public DashboardSummaryResponse summary(Instant from, Instant to, Instant now) {
        return summary(from, to, now, false);
    }

    /** excludeBots：不算機器人的流水、注單、註冊（彩池照常） */
    public DashboardSummaryResponse summary(Instant from, Instant to, Instant now, boolean excludeBots) {
        if (!from.isBefore(to) || Duration.between(from, to).compareTo(MAX_RANGE) > 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
        List<String> exclude = excludeBots ? userService.botIds() : List.of();
        Map<WalletTransactionType, Long> sums = walletStatsService.sumByType(from, to, exclude);
        long bet = -sums.get(WalletTransactionType.BET);
        long payout = sums.get(WalletTransactionType.PAYOUT);
        TicketStats tickets = ticketStatsService.stats(from, to, exclude);

        return new DashboardSummaryResponse(from, to,
                bet, payout, bet - payout, ratio(payout, bet),
                sums.get(WalletTransactionType.SIGNUP_BONUS), sums.get(WalletTransactionType.DAILY_BONUS),
                sums.get(WalletTransactionType.ADJUSTMENT),
                userService.countRegistered(from, to, excludeBots),
                tickets.bettors(), tickets.tickets(), tickets.lines(), tickets.betTypes(),
                settlementService.currentJackpot(now));
    }

    /** 最近 days 天（含今天），依 zone 分天；days 超出 1～90 會被夾到範圍內 */
    public DashboardTrendResponse trend(int days, ZoneId zone, Instant now) {
        return trend(days, zone, now, false);
    }

    public DashboardTrendResponse trend(int days, ZoneId zone, Instant now, boolean excludeBots) {
        int n = Math.clamp(days, 1, MAX_TREND_DAYS);
        LocalDate today = LocalDate.ofInstant(now, zone);
        // 跟每日報表同一份計算，只是取儀表板要的欄位
        List<DashboardTrendResponse.Day> result = reportService.dailyRows(today.minusDays(n - 1L), today, zone, excludeBots).stream()
                .map(d -> new DashboardTrendResponse.Day(d.date(), d.betAmount(), d.payout(), d.profit(),
                        d.signupBonus() + d.dailyBonus(), d.newUsers(), d.bettors(), d.tickets()))
                .toList();
        return new DashboardTrendResponse(zone.getId(), result);
    }

    /** 回收率，四捨五入到小數 4 位；分母是 0 時沒有意義，回 null */
    static Double ratio(long payout, long bet) {
        return bet == 0 ? null : Math.round(payout * 10000.0 / bet) / 10000.0;
    }
}
