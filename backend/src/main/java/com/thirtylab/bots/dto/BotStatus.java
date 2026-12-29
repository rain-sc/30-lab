package com.thirtylab.bots.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/** 機器人目前的狀態（記憶體裡的，後端重啟會歸零） */
public record BotStatus(
        @Schema(description = "背景工作最近 5 秒內有跑（後端用 app.scheduling.enabled=false 啟動時是 false）", requiredMode = REQUIRED) boolean alive,
        @Schema(description = "最後一次跑的時間", requiredMode = NOT_REQUIRED, nullable = true) Instant lastTickAt,
        @Schema(description = "準備好的機器人數", requiredMode = REQUIRED) int rosterSize,
        @Schema(description = "這一期", requiredMode = NOT_REQUIRED, nullable = true) DrawProgress currentDraw,
        @Schema(description = "最近的動態，新的在前（最多 200 則）", requiredMode = REQUIRED) List<BotEvent> events) {

    public record DrawProgress(
            @Schema(requiredMode = REQUIRED) String drawNo,
            @Schema(description = "這期會下注的機器人", requiredMode = REQUIRED) int planned,
            @Schema(description = "還沒輪到的", requiredMode = REQUIRED) int pending,
            @Schema(description = "下注成功", requiredMode = REQUIRED) int placed,
            @Schema(description = "略過（積分不足、已截止、維護中、被停用）", requiredMode = REQUIRED) int skipped,
            @Schema(description = "失敗（其他錯誤）", requiredMode = REQUIRED) int failed,
            @Schema(description = "注數", requiredMode = REQUIRED) long lines,
            @Schema(description = "投注額", requiredMode = REQUIRED) long amount) {
    }
}
