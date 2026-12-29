package com.thirtylab.admin.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

public record DashboardTrendResponse(
        @Schema(description = "分天用的時區（IANA）", requiredMode = REQUIRED, example = "Asia/Taipei") String timezone,
        @Schema(description = "由舊到新，每天一筆（沒有資料的天也有，數字是 0）；最後一筆是今天（還沒過完）", requiredMode = REQUIRED)
        List<Day> days) {

    public record Day(
            @Schema(description = "日期（該時區）", requiredMode = REQUIRED, example = "2026-12-29") String date,
            @Schema(description = "投注額", requiredMode = REQUIRED) long betAmount,
            @Schema(description = "派彩", requiredMode = REQUIRED) long payout,
            @Schema(description = "系統盈虧 = 投注額 − 派彩", requiredMode = REQUIRED) long profit,
            @Schema(description = "發出的獎勵（註冊 + 簽到）", requiredMode = REQUIRED) long bonus,
            @Schema(description = "新註冊人數", requiredMode = REQUIRED) long newUsers,
            @Schema(description = "下注人數（去重）", requiredMode = REQUIRED) long bettors,
            @Schema(description = "注單數", requiredMode = REQUIRED) long tickets) {
    }
}
