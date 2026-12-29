package com.thirtylab.cleanup.model;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/** 一次清理的結果（存在 CleanupConfig.lastRun） */
public record CleanupRun(
        @Schema(requiredMode = REQUIRED) Instant startedAt,
        @Schema(requiredMode = REQUIRED) Instant finishedAt,
        @Schema(description = "AUTO = 用量超過門檻自動清、MANUAL = 後台按「立即清理」", requiredMode = REQUIRED) Trigger trigger,
        @Schema(description = "清掉這個時間以前的資料", requiredMode = REQUIRED) Instant cutoff,
        @Schema(description = "刪掉的注單數", requiredMode = REQUIRED) long tickets,
        @Schema(description = "刪掉的積分流水數", requiredMode = REQUIRED) long transactions,
        @Schema(description = "清理前的用量（bytes）", requiredMode = REQUIRED) long usedBytesBefore,
        @Schema(description = "清理後的用量（bytes）", requiredMode = REQUIRED) long usedBytesAfter,
        @Schema(description = "失敗時的錯誤訊息（成功是 null；失敗前已經清掉的照樣算數）", requiredMode = NOT_REQUIRED, nullable = true) String error,
        @Schema(description = "執行的管理員帳號（自動清理是 null）", requiredMode = NOT_REQUIRED, nullable = true) String by) {

    public enum Trigger { AUTO, MANUAL }
}
