package com.thirtylab.admin.dto;

import com.thirtylab.betting.dto.TicketStats.BetTypeStat;
import com.thirtylab.settlement.dto.JackpotResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

public record DashboardSummaryResponse(
        @Schema(description = "統計區間起（含）", requiredMode = REQUIRED) Instant from,
        @Schema(description = "統計區間迄（不含）", requiredMode = REQUIRED) Instant to,

        @Schema(description = "投注額（BET 流水，正數）", requiredMode = REQUIRED) long betAmount,
        @Schema(description = "派彩（PAYOUT 流水）", requiredMode = REQUIRED) long payout,
        @Schema(description = "系統盈虧 = 投注額 − 派彩（正數是系統賺）", requiredMode = REQUIRED) long profit,
        @Schema(description = "回收率 = 派彩 ÷ 投注額（0.85 = 85%）；沒有投注時是 null", requiredMode = NOT_REQUIRED, nullable = true)
        Double payoutRatio,

        @Schema(description = "發出的註冊獎勵", requiredMode = REQUIRED) long signupBonus,
        @Schema(description = "發出的每日簽到獎勵", requiredMode = REQUIRED) long dailyBonus,
        @Schema(description = "後台手動調整的淨額（加的減掉扣的）", requiredMode = REQUIRED) long adjustment,

        @Schema(description = "新註冊人數", requiredMode = REQUIRED) long newUsers,
        @Schema(description = "下注人數（去重）", requiredMode = REQUIRED) long bettors,
        @Schema(description = "注單數", requiredMode = REQUIRED) long tickets,
        @Schema(description = "注數（複式、膽拖展開後）", requiredMode = REQUIRED) long lines,
        @Schema(description = "各玩法（依注單的下注時間）", requiredMode = REQUIRED) List<BetTypeStat> betTypes,

        @Schema(description = "目前這期的頭獎彩池（跟統計區間無關）", requiredMode = REQUIRED) JackpotResponse jackpot) {
}
