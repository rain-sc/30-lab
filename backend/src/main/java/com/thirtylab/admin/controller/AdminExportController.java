package com.thirtylab.admin.controller;

import com.thirtylab.admin.audit.Audited;
import com.thirtylab.admin.export.AdminExportService;
import com.thirtylab.admin.model.AuditAction;
import com.thirtylab.admin.service.AuditLogService;
import com.thirtylab.betting.model.BetType;
import com.thirtylab.betting.model.TicketStatus;
import com.thirtylab.betting.service.TicketQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * CSV 匯出（UTF-8 含 BOM，最多 10,000 筆）。權限跟對應的頁面一樣；每次匯出都記審計（EXPORT_CSV）。
 * 共用參數：tz（時間欄位的時區，預設 UTC）、lang（欄位標題的語言：zh-TW / en，預設中文）。
 * 回應標頭：X-Export-Total（符合條件的總數）、X-Export-Rows（實際匯出的筆數）、X-Export-Truncated（有沒有被截斷）。
 */
@RestController
@RequestMapping("/api/admin/exports")
@RequiredArgsConstructor
@Tag(name = "Admin Exports", description = "後台：CSV 匯出")
public class AdminExportController {

    private static final String CSV_DOC = "text/csv（UTF-8 含 BOM）；失敗時是一般的 { code, msg, data } JSON";

    private final AdminExportService exportService;

    @GetMapping("/daily-report")
    @PreAuthorize("hasRole('VIEWER')")
    @Audited(action = AuditAction.EXPORT_CSV, detail = "{ report: 'daily-report', from: #from.toString(), to: #to.toString(), excludeBots: #excludeBots }")
    @Operation(summary = "每日報表（最後一列是合計）", responses = @ApiResponse(responseCode = "200", description = CSV_DOC,
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary"))))
    public ResponseEntity<byte[]> dailyReport(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "UTC") ZoneId tz,
            @RequestParam(required = false) String lang,
            @RequestParam(defaultValue = "false") boolean excludeBots) {
        return exportService.daily(from, to, tz, lang, excludeBots);
    }

    @GetMapping("/draw-report")
    @PreAuthorize("hasRole('VIEWER')")
    @Audited(action = AuditAction.EXPORT_CSV, detail = "{ report: 'draw-report', from: #from.toString(), to: #to.toString() }")
    @Operation(summary = "每期報表（最多 31 天）", responses = @ApiResponse(responseCode = "200", description = CSV_DOC,
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary"))))
    public ResponseEntity<byte[]> drawReport(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "UTC") ZoneId tz,
            @RequestParam(required = false) String lang) {
        return exportService.draws(from, to, tz, lang);
    }

    @GetMapping("/tickets")
    @PreAuthorize("hasRole('OPERATOR')")
    @Audited(action = AuditAction.EXPORT_CSV,
            detail = "{ report: 'tickets', userId: #userId, drawNo: #drawNo, status: #status?.name(), betType: #betType?.name() }")
    @Operation(summary = "注單（條件同 GET /api/admin/tickets）", responses = @ApiResponse(responseCode = "200", description = CSV_DOC,
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary"))))
    public ResponseEntity<byte[]> tickets(
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) String drawNo,
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false) BetType betType,
            @RequestParam(defaultValue = "UTC") ZoneId tz,
            @RequestParam(required = false) String lang) {
        return exportService.tickets(new TicketQueryService.Filter(userId, drawNo, status, betType), tz, lang);
    }

    @GetMapping("/players")
    @PreAuthorize("hasRole('OPERATOR')")
    @Audited(action = AuditAction.EXPORT_CSV, detail = "{ report: 'players', keyword: #keyword, disabled: #disabled, bot: #bot }")
    @Operation(summary = "玩家（條件同 GET /api/admin/players）", responses = @ApiResponse(responseCode = "200", description = CSV_DOC,
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary"))))
    public ResponseEntity<byte[]> players(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Boolean disabled,
            @RequestParam(required = false) Boolean bot,
            @RequestParam(defaultValue = "UTC") ZoneId tz,
            @RequestParam(required = false) String lang) {
        return exportService.players(keyword, disabled, bot, tz, lang);
    }

    @GetMapping("/players/{id}/transactions")
    @PreAuthorize("hasRole('OPERATOR')")
    @Audited(action = AuditAction.EXPORT_CSV, target = "#id", detail = "{ report: 'player-transactions' }")
    @Operation(summary = "某個玩家的積分流水（含調整原因）", responses = @ApiResponse(responseCode = "200", description = CSV_DOC,
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary"))))
    public ResponseEntity<byte[]> playerTransactions(
            @PathVariable String id,
            @RequestParam(defaultValue = "UTC") ZoneId tz,
            @RequestParam(required = false) String lang) {
        return exportService.playerTransactions(id, tz, lang);
    }

    @GetMapping("/audit-logs")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Audited(action = AuditAction.EXPORT_CSV,
            detail = "{ report: 'audit-logs', action: #action, actorId: #actorId, success: #success }")
    @Operation(summary = "審計日誌（條件同 GET /api/admin/audit-logs）", responses = @ApiResponse(responseCode = "200", description = CSV_DOC,
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary"))))
    public ResponseEntity<byte[]> auditLogs(
            @RequestParam(required = false) com.thirtylab.admin.model.AuditAction action,
            @RequestParam(required = false) String actorId,
            @RequestParam(required = false) Boolean success,
            @Parameter(description = "起（含），UTC ISO") @RequestParam(required = false) Instant from,
            @Parameter(description = "迄（不含），UTC ISO") @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "UTC") ZoneId tz,
            @RequestParam(required = false) String lang) {
        return exportService.auditLogs(new AuditLogService.Filter(action, actorId, success, from, to), tz, lang);
    }
}
