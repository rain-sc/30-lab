package com.thirtylab.admin.controller;

import com.thirtylab.admin.audit.Audited;
import com.thirtylab.admin.dto.AdjustPointsRequest;
import com.thirtylab.admin.dto.AdjustPointsResponse;
import com.thirtylab.admin.dto.AdminPlayerDetailResponse;
import com.thirtylab.admin.dto.AdminPlayerResponse;
import com.thirtylab.admin.dto.AdminWalletTransactionResponse;
import com.thirtylab.admin.dto.ResetPlayerPasswordRequest;
import com.thirtylab.admin.dto.UpdatePlayerRequest;
import com.thirtylab.admin.model.AuditAction;
import com.thirtylab.admin.service.AdminPlayerService;
import com.thirtylab.common.PageResult;
import com.thirtylab.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/players")
@RequiredArgsConstructor
@PreAuthorize("hasRole('OPERATOR')")
@Tag(name = "Admin Players", description = "後台：玩家管理（OPERATOR 以上）")
public class AdminPlayerController {

    private final AdminPlayerService playerService;

    @GetMapping
    @Operation(summary = "搜尋玩家，依註冊時間由新到舊")
    public Result<PageResult<AdminPlayerResponse>> search(
            @Parameter(description = "帳號開頭、暱稱包含（不分大小寫），或完整的使用者 id") @RequestParam(required = false) String keyword,
            @Parameter(description = "true = 只看停用的、false = 只看啟用的；不帶 = 全部") @RequestParam(required = false) Boolean disabled,
            @Parameter(description = "true = 只看機器人、false = 只看真人；不帶 = 全部") @RequestParam(required = false) Boolean bot,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.ok(playerService.search(keyword, disabled, bot, page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "玩家詳情：餘額、是否在線、累計下注")
    public Result<AdminPlayerDetailResponse> detail(@PathVariable String id) {
        return Result.ok(playerService.detail(id));
    }

    @PatchMapping("/{id}")
    @Audited(action = AuditAction.PLAYER_UPDATE, target = "#id", detail = "#req.auditDetail()")
    @Operation(summary = "停用 / 重新啟用玩家（停用會同時踢下線，被停用的人登入是 40103）")
    public Result<AdminPlayerResponse> update(@PathVariable String id, @Valid @RequestBody UpdatePlayerRequest req) {
        return Result.ok(playerService.setDisabled(id, req.disabled()));
    }

    @PostMapping("/{id}/kick")
    @Audited(action = AuditAction.PLAYER_KICK, target = "#id", detail = "{ kicked: #data?.get('kicked') }")
    @Operation(summary = "踢下線（刪掉 session，玩家下一個請求是 40100）；data.kicked = 有沒有真的踢掉一個登入中的 session")
    public Result<Map<String, Boolean>> kick(@PathVariable String id) {
        return Result.ok(Map.of("kicked", playerService.kick(id)));
    }

    @PostMapping("/{id}/password")
    @Audited(action = AuditAction.PLAYER_RESET_PASSWORD, target = "#id", detail = "#req.auditDetail()")
    @Operation(summary = "重設玩家密碼（8–64 個字元）並踢下線，玩家要用新密碼重新登入；data.kicked = 有沒有踢掉一個登入中的 session")
    public Result<Map<String, Boolean>> resetPassword(@PathVariable String id, @Valid @RequestBody ResetPlayerPasswordRequest req) {
        return Result.ok(Map.of("kicked", playerService.resetPassword(id, req.password())));
    }

    @PostMapping("/{id}/adjustments")
    @Audited(action = AuditAction.PLAYER_ADJUST_POINTS, target = "#id", detail = "#req.auditDetail()")
    @Operation(summary = "手動調整積分（ADJUSTMENT 流水，正數加、負數扣；扣到不夠是 40902；同一個 requestId 重送是 40906）")
    public Result<AdjustPointsResponse> adjust(@PathVariable String id, @Valid @RequestBody AdjustPointsRequest req) {
        return Result.ok(playerService.adjust(id, req));
    }

    @GetMapping("/{id}/transactions")
    @Operation(summary = "玩家的積分流水（含調整原因），由新到舊")
    public Result<PageResult<AdminWalletTransactionResponse>> transactions(
            @PathVariable String id,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.ok(playerService.transactions(id, page, size));
    }
}
