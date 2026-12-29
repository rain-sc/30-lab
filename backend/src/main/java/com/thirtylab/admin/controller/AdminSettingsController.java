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
import io.swagger.v3.oas.annotations.media.Schema;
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

    public record UpdateDrawWeightsRequest(
            @Schema(description = "每個號碼的權重（index 0 是號碼 1；長度 = 球數；0～100，至少 7 個大於 0）。null 或全部一樣 = 恢復等機率",
                    requiredMode = Schema.RequiredMode.NOT_REQUIRED, nullable = true)
            java.util.List<Integer> weights) {

        public java.util.Map<String, Object> auditDetail(Integer version) {
            java.util.Map<String, Object> d = new java.util.LinkedHashMap<>();
            d.put("version", version);
            d.put("weights", weights == null ? "uniform" : weights);
            return d;
        }
    }

    @PutMapping("/draw-weights")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Audited(action = AuditAction.DRAW_WEIGHTS_UPDATE, target = "#data?.version()?.toString()", detail = "#req.auditDetail(#data?.version())")
    @Operation(summary = "開獎權重存成新的版本（其他設定沿用），下一期開始生效、公開在 GET /api/game/rules。長度、範圍不合理是 40004")
    public Result<GameSettingsResponse> updateDrawWeights(@AuthenticationPrincipal String adminId,
                                                         @Valid @RequestBody UpdateDrawWeightsRequest req) {
        return Result.ok(settingsService.updateDrawWeights(req.weights(), adminId));
    }
}
