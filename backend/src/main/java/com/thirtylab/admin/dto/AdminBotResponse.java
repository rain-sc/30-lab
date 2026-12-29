package com.thirtylab.admin.dto;

import com.thirtylab.bots.dto.BotStatus;
import com.thirtylab.bots.model.BotConfig;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

public record AdminBotResponse(
        @Schema(requiredMode = REQUIRED) Config config,
        @Schema(requiredMode = REQUIRED) BotStatus status) {

    public record Config(
            @Schema(description = "開著：後端每秒讓機器人簽到、下注", requiredMode = REQUIRED) boolean enabled,
            @Schema(description = "機器人數量（bot_001 ～ bot_{count}）", requiredMode = REQUIRED) int count,
            @Schema(requiredMode = NOT_REQUIRED, nullable = true) Instant updatedAt,
            @Schema(description = "最後修改的管理員帳號", requiredMode = NOT_REQUIRED, nullable = true) String updatedBy) {
    }

    public static Config config(BotConfig c, String updatedByUsername) {
        return new Config(c.isEnabled(), c.getCount(), c.getUpdatedAt(), updatedByUsername);
    }
}
