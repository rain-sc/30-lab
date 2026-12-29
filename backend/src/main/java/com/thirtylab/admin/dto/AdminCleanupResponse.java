package com.thirtylab.admin.dto;

import com.thirtylab.cleanup.dto.DbUsage;
import com.thirtylab.cleanup.model.CleanupConfig;
import com.thirtylab.cleanup.model.CleanupRun;
import com.thirtylab.cleanup.service.CleanupService;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

public record AdminCleanupResponse(
        @Schema(requiredMode = REQUIRED) CleanupSettings config,
        @Schema(requiredMode = REQUIRED) DbUsage usage,
        @Schema(requiredMode = REQUIRED) CleanupPreview preview,
        @Schema(description = "true = 清理正在跑（後台每幾秒重新讀一次，直到變回 false）", requiredMode = REQUIRED) boolean running,
        @Schema(description = "最後一次清理；從沒清過是 null", requiredMode = NOT_REQUIRED, nullable = true) CleanupRun lastRun) {

    public record CleanupSettings(
            @Schema(description = "開著：每小時檢查一次，用量超過門檻就自動清", requiredMode = REQUIRED) boolean autoEnabled,
            @Schema(description = "機器人資料保留幾天（7～365）", requiredMode = REQUIRED) int retentionDays,
            @Schema(description = "用量到容量的幾 % 開始自動清（50～95）", requiredMode = REQUIRED) int thresholdPercent,
            @Schema(description = "資料庫容量 MB（Atlas 免費版 512）", requiredMode = REQUIRED) int quotaMb,
            @Schema(requiredMode = NOT_REQUIRED, nullable = true) Instant updatedAt,
            @Schema(description = "最後修改的管理員帳號", requiredMode = NOT_REQUIRED, nullable = true) String updatedBy) {
    }

    public record CleanupPreview(
            @Schema(description = "現在清的話，會清掉這個時間以前的資料", requiredMode = REQUIRED) Instant cutoff,
            @Schema(description = "會刪掉的機器人注單數（已結算的）", requiredMode = REQUIRED) long tickets,
            @Schema(description = "會刪掉的機器人下注、派彩流水數", requiredMode = REQUIRED) long transactions) {
    }

    public static AdminCleanupResponse of(CleanupConfig c, String updatedByUsername, DbUsage usage,
                                          CleanupService.Preview preview, boolean running) {
        return new AdminCleanupResponse(
                new CleanupSettings(c.isAutoEnabled(), c.getRetentionDays(), c.getThresholdPercent(), c.getQuotaMb(), c.getUpdatedAt(), updatedByUsername),
                usage, new CleanupPreview(preview.cutoff(), preview.tickets(), preview.transactions()), running, c.getLastRun());
    }
}
