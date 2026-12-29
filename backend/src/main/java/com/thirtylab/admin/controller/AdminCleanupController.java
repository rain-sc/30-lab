package com.thirtylab.admin.controller;

import com.thirtylab.admin.audit.Audited;
import com.thirtylab.admin.dto.AdminCleanupResponse;
import com.thirtylab.admin.model.Admin;
import com.thirtylab.admin.model.AuditAction;
import com.thirtylab.admin.repository.AdminRepository;
import com.thirtylab.cleanup.model.CleanupConfig;
import com.thirtylab.cleanup.service.CleanupService;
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

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/cleanup")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
@Tag(name = "Admin Cleanup", description = "後台：資料庫用量、清理機器人的舊資料（SUPER_ADMIN）")
public class AdminCleanupController {

    private final CleanupService cleanupService;
    private final AdminRepository adminRepository;

    public record UpdateCleanupRequest(
            @Schema(description = "自動清理開關", requiredMode = Schema.RequiredMode.REQUIRED) @NotNull Boolean autoEnabled,
            @Schema(description = "保留天數 7～365", requiredMode = Schema.RequiredMode.REQUIRED)
            @NotNull @Min(CleanupConfig.MIN_RETENTION_DAYS) @Max(CleanupConfig.MAX_RETENTION_DAYS) Integer retentionDays,
            @Schema(description = "自動清理的門檻 50～95（%）", requiredMode = Schema.RequiredMode.REQUIRED)
            @NotNull @Min(CleanupConfig.MIN_THRESHOLD) @Max(CleanupConfig.MAX_THRESHOLD) Integer thresholdPercent,
            @Schema(description = "資料庫容量 MB", requiredMode = Schema.RequiredMode.REQUIRED)
            @NotNull @Min(CleanupConfig.MIN_QUOTA_MB) @Max(CleanupConfig.MAX_QUOTA_MB) Integer quotaMb) {

        public Map<String, Object> auditDetail() {
            return Map.of("autoEnabled", autoEnabled, "retentionDays", retentionDays,
                    "thresholdPercent", thresholdPercent, "quotaMb", quotaMb);
        }
    }

    @GetMapping
    @Operation(summary = "資料庫用量、清理設定、現在清會刪幾筆、最後一次清理的結果")
    public Result<AdminCleanupResponse> get() {
        return Result.ok(response(cleanupService.config()));
    }

    @PutMapping
    @Audited(action = AuditAction.CLEANUP_UPDATE, detail = "#req.auditDetail()")
    @Operation(summary = "修改清理設定（自動清理開關、保留天數、門檻、容量）；馬上生效")
    public Result<AdminCleanupResponse> update(@AuthenticationPrincipal String adminId, @Valid @RequestBody UpdateCleanupRequest req) {
        return Result.ok(response(cleanupService.update(req.autoEnabled(), req.retentionDays(), req.thresholdPercent(), req.quotaMb(), adminId)));
    }

    @PostMapping("/run")
    @Audited(action = AuditAction.CLEANUP_RUN, detail = "#data == null ? null : {'tickets': #data.preview().tickets(), 'transactions': #data.preview().transactions(), 'cutoff': #data.preview().cutoff().toString()}")
    @Operation(summary = "立即清理（不管門檻）：在背景跑，回傳時 running = true；已經在跑時回 40907。刪掉的資料救不回來")
    public Result<AdminCleanupResponse> run(@AuthenticationPrincipal String adminId) {
        CleanupConfig config = cleanupService.config();
        // 先算預估（給審計記錄），再開始；開始之後再算就是邊刪邊數了
        var preview = cleanupService.preview(config, Instant.now());
        cleanupService.startManual(username(adminId));
        return Result.ok(AdminCleanupResponse.of(config, username(config.getUpdatedBy()), cleanupService.usage(config),
                preview, true));
    }

    private AdminCleanupResponse response(CleanupConfig config) {
        return AdminCleanupResponse.of(config, username(config.getUpdatedBy()), cleanupService.usage(config),
                cleanupService.preview(config, Instant.now()), cleanupService.isRunning());
    }

    private String username(String adminId) {
        return adminId == null ? null : adminRepository.findById(adminId).map(Admin::getUsername).orElse(null);
    }
}
