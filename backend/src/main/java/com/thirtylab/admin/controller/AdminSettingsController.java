package com.thirtylab.admin.controller;

import com.thirtylab.admin.audit.Audited;
import com.thirtylab.admin.dto.AdminSettingsResponse;
import com.thirtylab.admin.dto.GameSettingsResponse;
import com.thirtylab.admin.dto.UpdateSettingsRequest;
import com.thirtylab.admin.model.AuditAction;
import com.thirtylab.admin.service.AdminSettingsService;
import com.thirtylab.common.PageResult;
import com.thirtylab.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

@RestController
@RequestMapping("/api/admin/settings")
@RequiredArgsConstructor
@Tag(name = "Admin Settings", description = "後台：遊戲設定（看：任何角色；改：SUPER_ADMIN）")
public class AdminSettingsController {

    private final AdminSettingsService settingsService;

    @GetMapping
    @PreAuthorize("hasRole('VIEWER')")
    @Operation(summary = "目前的遊戲設定、這一期用的版本、結構性設定（唯讀）")
    public Result<AdminSettingsResponse> get() {
        return Result.ok(settingsService.get(Instant.now()));
    }

    @GetMapping("/history")
    @PreAuthorize("hasRole('VIEWER')")
    @Operation(summary = "所有版本，由新到舊")
    public Result<PageResult<GameSettingsResponse>> history(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.ok(settingsService.history(page, size));
    }

    @PutMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Audited(action = AuditAction.SETTINGS_UPDATE, target = "#data?.version()?.toString()", detail = "#req.auditDetail(#data?.version())")
    @Operation(summary = "儲存成新的版本：獎金、下注上限從下一期開始生效，獎勵立刻生效。欄位範圍錯 40001，欄位之間不合理 40004")
    public Result<GameSettingsResponse> update(@AuthenticationPrincipal String adminId, @Valid @RequestBody UpdateSettingsRequest req) {
        return Result.ok(settingsService.update(req, adminId));
    }
}
