package com.thirtylab.admin.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

public record AdminSettingsResponse(
        @Schema(description = "最新的設定（下一期開放時會用的；獎勵已經生效）", requiredMode = REQUIRED) GameSettingsResponse latest,
        @Schema(description = "目前這一期", requiredMode = REQUIRED) CurrentDraw currentDraw,
        @Schema(description = "結構性的設定：只能改 application.properties，後台唯讀", requiredMode = REQUIRED) Structural structural) {

    public record CurrentDraw(
            @Schema(requiredMode = REQUIRED) String drawNo,
            @Schema(description = "這一期用的設定版本；跟 latest.version 不同時，表示新設定要等下一期才生效", requiredMode = REQUIRED)
            int settingsVersion) {
    }

    public record Structural(
            @Schema(description = "球數（1 ~ maxNumber）", requiredMode = REQUIRED) int maxNumber,
            @Schema(description = "每注積分", requiredMode = REQUIRED) long pointsPerBet,
            @Schema(description = "每幾秒開一期", requiredMode = REQUIRED) long drawIntervalSeconds,
            @Schema(description = "開獎前幾秒截止下注", requiredMode = REQUIRED) long bettingCutoffSeconds) {
    }
}
