package com.thirtylab.admin.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

public record DailyReportResponse(
        @Schema(description = "分天用的時區", requiredMode = REQUIRED, example = "Asia/Taipei") String timezone,
        @Schema(description = "第一天（含）", requiredMode = REQUIRED) LocalDate from,
        @Schema(description = "最後一天（含）", requiredMode = REQUIRED) LocalDate to,
        @Schema(description = "每天一筆，由舊到新；沒有資料的天數字是 0", requiredMode = REQUIRED) List<Day> days,
        @Schema(description = "整個區間的合計；bettors 是整段去重，不是每天加總", requiredMode = REQUIRED) Totals totals) {

    public record Day(
            @Schema(requiredMode = REQUIRED, example = "2026-12-29") String date,
            @Schema(description = "投注額", requiredMode = REQUIRED) long betAmount,
            @Schema(description = "派彩", requiredMode = REQUIRED) long payout,
            @Schema(description = "系統盈虧 = 投注額 − 派彩", requiredMode = REQUIRED) long profit,
            @Schema(description = "回收率 = 派彩 ÷ 投注額；沒有投注是 null", requiredMode = NOT_REQUIRED, nullable = true) Double payoutRatio,
            @Schema(description = "註冊贈送", requiredMode = REQUIRED) long signupBonus,
            @Schema(description = "每日簽到", requiredMode = REQUIRED) long dailyBonus,
            @Schema(description = "後台手動調整（淨額）", requiredMode = REQUIRED) long adjustment,
            @Schema(description = "新註冊", requiredMode = REQUIRED) long newUsers,
            @Schema(description = "下注人數（當天去重）", requiredMode = REQUIRED) long bettors,
            @Schema(description = "注單數", requiredMode = REQUIRED) long tickets,
            @Schema(description = "注數", requiredMode = REQUIRED) long lines) {
    }

    public record Totals(
            @Schema(requiredMode = REQUIRED) long betAmount,
            @Schema(requiredMode = REQUIRED) long payout,
            @Schema(requiredMode = REQUIRED) long profit,
            @Schema(requiredMode = NOT_REQUIRED, nullable = true) Double payoutRatio,
            @Schema(requiredMode = REQUIRED) long signupBonus,
            @Schema(requiredMode = REQUIRED) long dailyBonus,
            @Schema(requiredMode = REQUIRED) long adjustment,
            @Schema(requiredMode = REQUIRED) long newUsers,
            @Schema(description = "整段區間的下注人數（去重）", requiredMode = REQUIRED) long bettors,
            @Schema(requiredMode = REQUIRED) long tickets,
            @Schema(requiredMode = REQUIRED) long lines) {
    }
}
