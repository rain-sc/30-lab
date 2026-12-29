package com.thirtylab.admin.export;

import com.thirtylab.account.model.User;
import com.thirtylab.account.service.UserService;
import com.thirtylab.admin.dto.DailyReportResponse;
import com.thirtylab.admin.dto.DrawReportRow;
import com.thirtylab.admin.export.CsvExport.Column;
import com.thirtylab.admin.model.AuditLog;
import com.thirtylab.admin.service.AdminReportService;
import com.thirtylab.admin.service.AuditLogService;
import com.thirtylab.betting.model.Ticket;
import com.thirtylab.betting.service.TicketQueryService;
import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.common.Limited;
import com.thirtylab.wallet.model.WalletTransaction;
import com.thirtylab.wallet.service.WalletService;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 各種 CSV 的欄位定義和資料來源（資料都透過各模組的 Service 拿） */
@Service
@RequiredArgsConstructor
public class AdminExportService {

    private static final int MAX = CsvExport.MAX_ROWS;

    private final AdminReportService reportService;
    private final TicketQueryService ticketQueryService;
    private final UserService userService;
    private final WalletService walletService;
    private final AuditLogService auditLogService;

    // ===== 每日報表（最後一列是合計） =====

    private static final List<Column<DailyReportResponse.Day>> DAILY = List.of(
            Column.of("日期", "Date", DailyReportResponse.Day::date),
            Column.of("投注額", "Bets", DailyReportResponse.Day::betAmount),
            Column.of("派彩", "Payouts", DailyReportResponse.Day::payout),
            Column.of("系統盈虧", "House profit", DailyReportResponse.Day::profit),
            Column.of("回收率", "Payout ratio", DailyReportResponse.Day::payoutRatio),
            Column.of("註冊贈送", "Sign-up bonus", DailyReportResponse.Day::signupBonus),
            Column.of("每日簽到", "Daily bonus", DailyReportResponse.Day::dailyBonus),
            Column.of("手動調整", "Adjustments", DailyReportResponse.Day::adjustment),
            Column.of("新註冊", "New sign-ups", DailyReportResponse.Day::newUsers),
            Column.of("下注人數", "Players who bet", DailyReportResponse.Day::bettors),
            Column.of("注單數", "Tickets", DailyReportResponse.Day::tickets),
            Column.of("注數", "Lines", DailyReportResponse.Day::lines));

    public ResponseEntity<byte[]> daily(LocalDate from, LocalDate to, ZoneId zone, String lang, boolean excludeBots) {
        DailyReportResponse report = reportService.daily(from, to, zone, excludeBots);
        DailyReportResponse.Totals t = report.totals();
        List<DailyReportResponse.Day> rows = new ArrayList<>(report.days());
        rows.add(new DailyReportResponse.Day(CsvExport.english(lang) ? "Total" : "合計", t.betAmount(), t.payout(), t.profit(),
                t.payoutRatio(), t.signupBonus(), t.dailyBonus(), t.adjustment(), t.newUsers(), t.bettors(), t.tickets(), t.lines()));
        return CsvExport.response("daily-report", rows, rows.size(), DAILY, lang, zone);
    }

    // ===== 每期報表 =====

    private static final List<Column<DrawReportRow>> DRAWS = List.of(
            Column.of("期數", "Draw", DrawReportRow::drawNo),
            Column.of("狀態", "Status", DrawReportRow::status),
            Column.of("開獎時間", "Draw time", DrawReportRow::drawAt),
            Column.of("開獎號碼", "Numbers", r -> joinNumbers(r.numbers())),
            Column.of("特別號碼", "Special", DrawReportRow::specialNumber),
            Column.of("注單數", "Tickets", DrawReportRow::tickets),
            Column.of("注數", "Lines", DrawReportRow::lines),
            Column.of("投注額", "Bets", DrawReportRow::betAmount),
            Column.of("派彩", "Payouts", DrawReportRow::payout),
            Column.of("盈虧", "Profit", DrawReportRow::profit),
            Column.of("中獎人數", "Winners", DrawReportRow::winnerCount),
            Column.of("頭獎彩池", "Jackpot pool", DrawReportRow::poolAmount),
            Column.of("頭獎注數", "Jackpot lines", DrawReportRow::jackpotWinners),
            Column.of("滾入下一期", "Rolled over", DrawReportRow::jackpotRollover),
            Column.of("設定版本", "Settings version", DrawReportRow::settingsVersion));

    public ResponseEntity<byte[]> draws(LocalDate from, LocalDate to, ZoneId zone, String lang) {
        Limited<DrawReportRow> rows = reportService.exportDraws(from, to, zone, MAX);
        return CsvExport.response("draw-report", rows.rows(), rows.total(), DRAWS, lang, zone);
    }

    // ===== 注單 =====

    private record TicketRow(Ticket ticket, User user) {
    }

    private static final List<Column<TicketRow>> TICKETS = List.of(
            Column.of("下注時間", "Placed at", r -> r.ticket().getCreatedAt()),
            Column.of("注單 id", "Ticket ID", r -> r.ticket().getId()),
            Column.of("玩家 id", "Player ID", r -> r.ticket().getUserId()),
            Column.of("帳號", "Username", r -> r.user() == null ? null : r.user().getUsername()),
            Column.of("暱稱", "Nickname", r -> r.user() == null ? null : r.user().getNickname()),
            Column.of("期數", "Draw", r -> r.ticket().getDrawNo()),
            Column.of("玩法", "Bet type", r -> r.ticket().getBetType()),
            Column.of("注數", "Lines", r -> r.ticket().getLines() == null ? 0 : r.ticket().getLines().size()),
            Column.of("投注額", "Stake", r -> r.ticket().getCost()),
            Column.of("狀態", "Status", r -> r.ticket().getStatus()),
            Column.of("獎金", "Payout", r -> r.ticket().getPayout()),
            Column.of("結算時間", "Settled at", r -> r.ticket().getSettledAt()));

    public ResponseEntity<byte[]> tickets(TicketQueryService.Filter filter, ZoneId zone, String lang) {
        Limited<Ticket> tickets = ticketQueryService.export(filter, MAX);
        Map<String, User> users = userService.byIds(tickets.rows().stream().map(Ticket::getUserId).distinct().toList());
        List<TicketRow> rows = tickets.rows().stream().map(t -> new TicketRow(t, users.get(t.getUserId()))).toList();
        return CsvExport.response("tickets", rows, tickets.total(), TICKETS, lang, zone);
    }

    // ===== 玩家 =====

    private record PlayerRow(User user, long balance) {
    }

    private static final List<Column<PlayerRow>> PLAYERS = List.of(
            Column.of("玩家 id", "Player ID", r -> r.user().getId()),
            Column.of("帳號", "Username", r -> r.user().getUsername()),
            Column.of("暱稱", "Nickname", r -> r.user().getNickname()),
            Column.of("積分餘額", "Balance", PlayerRow::balance),
            Column.of("停用", "Disabled", r -> r.user().isDisabled()),
            Column.of("機器人", "Bot", r -> r.user().isBot()),
            Column.of("停用時間", "Disabled at", r -> r.user().getDisabledAt()),
            Column.of("註冊時間", "Signed up", r -> r.user().getCreatedAt()));

    public ResponseEntity<byte[]> players(String keyword, Boolean disabled, Boolean bot, ZoneId zone, String lang) {
        Limited<User> users = userService.export(keyword, disabled, bot, MAX);
        Map<String, Long> balances = walletService.balances(users.rows().stream().map(User::getId).toList());
        List<PlayerRow> rows = users.rows().stream().map(u -> new PlayerRow(u, balances.getOrDefault(u.getId(), 0L))).toList();
        return CsvExport.response("players", rows, users.total(), PLAYERS, lang, zone);
    }

    // ===== 某個玩家的流水 =====

    private static final List<Column<WalletTransaction>> TRANSACTIONS = List.of(
            Column.of("時間", "Time", WalletTransaction::getCreatedAt),
            Column.of("類型", "Type", WalletTransaction::getType),
            Column.of("金額", "Amount", WalletTransaction::getAmount),
            Column.of("變動後餘額", "Balance after", WalletTransaction::getBalanceAfter),
            Column.of("關聯", "Reference", WalletTransaction::getRefId),
            Column.of("備註", "Note", WalletTransaction::getNote));

    public ResponseEntity<byte[]> playerTransactions(String userId, ZoneId zone, String lang) {
        User user = userService.find(userId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        Limited<WalletTransaction> rows = walletService.exportTransactions(userId, MAX);
        return CsvExport.response("transactions-" + user.getUsername(), rows.rows(), rows.total(), TRANSACTIONS, lang, zone);
    }

    // ===== 審計日誌 =====

    private static final List<Column<AuditLog>> AUDIT = List.of(
            Column.of("時間", "Time", AuditLog::getAt),
            Column.of("動作", "Action", AuditLog::getAction),
            Column.of("成功", "Success", AuditLog::isSuccess),
            Column.of("錯誤碼", "Error code", AuditLog::getErrorCode),
            Column.of("操作者 id", "Actor ID", AuditLog::getActorId),
            Column.of("操作者", "Actor", AuditLog::getActorUsername),
            Column.of("對象", "Target", AuditLog::getTargetId),
            Column.of("內容", "Detail", l -> l.getDetail() == null ? null : new Document(l.getDetail()).toJson()),
            Column.of("IP", "IP", AuditLog::getIp),
            Column.of("User-Agent", "User-Agent", AuditLog::getUserAgent));

    public ResponseEntity<byte[]> auditLogs(AuditLogService.Filter filter, ZoneId zone, String lang) {
        Limited<AuditLog> rows = auditLogService.export(filter, MAX);
        return CsvExport.response("audit-logs", rows.rows(), rows.total(), AUDIT, lang, zone);
    }

    private static String joinNumbers(List<Integer> numbers) {
        return numbers == null ? null : numbers.stream().map(String::valueOf).collect(Collectors.joining(" "));
    }
}
