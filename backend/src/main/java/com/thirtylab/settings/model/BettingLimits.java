package com.thirtylab.settings.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/** 下注上限 */
public record BettingLimits(
        @Schema(description = "單式：一張注單最多幾注", requiredMode = REQUIRED, example = "50") @Min(1) @Max(500) int maxLines,
        @Schema(description = "複式：最多選幾個號碼（7 個才算複式；10 個展開是 210 注）", requiredMode = REQUIRED, example = "10") @Min(7) @Max(15) int maxMultipleNumbers,
        @Schema(description = "膽拖：展開後最多幾注", requiredMode = REQUIRED, example = "210") @Min(1) @Max(5000) int maxBankerLines) {
}
