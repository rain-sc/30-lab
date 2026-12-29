package com.thirtylab.admin.controller;

import com.thirtylab.admin.audit.Audited;
import com.thirtylab.admin.dto.AdminBotResponse;
import com.thirtylab.admin.model.Admin;
import com.thirtylab.admin.model.AuditAction;
import com.thirtylab.admin.repository.AdminRepository;
import com.thirtylab.bots.model.BotConfig;
import com.thirtylab.bots.service.BotService;
import com.thirtylab.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/bots")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
@Tag(name = "Admin Bots", description = "後台：機器人玩家（SUPER_ADMIN）")
public class AdminBotController {

    private final BotService botService;
    private final AdminRepository adminRepository;

    public record UpdateBotsRequest(
            @Schema(description = "true = 開始、false = 停止（還沒送出的下注會取消）", requiredMode = Schema.RequiredMode.REQUIRED) @NotNull Boolean enabled,
            @Schema(description = "機器人數量 1～100", requiredMode = Schema.RequiredMode.REQUIRED) @NotNull @Min(1) @Max(BotConfig.MAX_COUNT) Integer count) {

        public Map<String, Object> auditDetail() {
            return Map.of("enabled", enabled, "count", count);
        }
    }

    @GetMapping
    @Operation(summary = "機器人的設定和目前狀態（這期進度、最近動態）")
    public Result<AdminBotResponse> get() {
        return Result.ok(response(botService.config()));
    }

    @PutMapping
    @Audited(action = AuditAction.BOTS_UPDATE, detail = "#req.auditDetail()")
    @Operation(summary = "開始 / 停止機器人、設定數量（1～100）；後端每秒讀一次，最晚 1 秒生效")
    public Result<AdminBotResponse> update(@AuthenticationPrincipal String adminId, @Valid @RequestBody UpdateBotsRequest req) {
        return Result.ok(response(botService.update(req.enabled(), req.count(), adminId)));
    }

    private AdminBotResponse response(BotConfig config) {
        String by = config.getUpdatedBy() == null ? null
                : adminRepository.findById(config.getUpdatedBy()).map(Admin::getUsername).orElse(null);
        return new AdminBotResponse(AdminBotResponse.config(config, by), botService.status());
    }
}
