package com.thirtylab.settings.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/** 獎金：頭獎是彩池平分（保底 + 每期投注額的百分比），二～七獎是每注固定金額 */
public record PrizeTable(
        @Schema(description = "頭獎彩池保底", requiredMode = REQUIRED, example = "500000") @Min(1) @Max(1_000_000_000) long jackpotFloor,
        @Schema(description = "每期投注額注入彩池的百分比", requiredMode = REQUIRED, example = "20") @Min(1) @Max(100) long jackpotRatePercent,
        @Schema(requiredMode = REQUIRED, example = "56000") @Min(1) @Max(100_000_000) long second,
        @Schema(requiredMode = REQUIRED, example = "6400") @Min(1) @Max(100_000_000) long third,
        @Schema(requiredMode = REQUIRED, example = "800") @Min(1) @Max(100_000_000) long fourth,
        @Schema(requiredMode = REQUIRED, example = "160") @Min(1) @Max(100_000_000) long fifth,
        @Schema(requiredMode = REQUIRED, example = "80") @Min(1) @Max(100_000_000) long sixth,
        @Schema(requiredMode = REQUIRED, example = "20") @Min(1) @Max(100_000_000) long seventh) {
}
