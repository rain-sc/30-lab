package com.thirtylab.settings.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/** 獎勵：改了立刻生效（下一個註冊、下一次簽到就用新的） */
public record Bonuses(
        @Schema(description = "新帳號註冊贈送", requiredMode = REQUIRED, example = "10000") @Min(0) @Max(1_000_000) long signupBonus,
        @Schema(description = "每日簽到", requiredMode = REQUIRED, example = "1000") @Min(0) @Max(1_000_000) long dailyBonus) {
}
