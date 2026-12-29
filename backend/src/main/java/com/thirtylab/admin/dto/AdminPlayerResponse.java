package com.thirtylab.admin.dto;

import com.thirtylab.account.model.User;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/** 後台的玩家（列表的一列） */
public record AdminPlayerResponse(
        @Schema(requiredMode = REQUIRED) String id,
        @Schema(description = "帳號（小寫）", requiredMode = REQUIRED) String username,
        @Schema(requiredMode = REQUIRED) String nickname,
        @Schema(description = "積分餘額；沒有錢包是 0", requiredMode = REQUIRED) long balance,
        @Schema(description = "被停用：不能登入", requiredMode = REQUIRED) boolean disabled,
        @Schema(description = "停用的時間", requiredMode = NOT_REQUIRED, nullable = true) Instant disabledAt,
        @Schema(description = "機器人帳號", requiredMode = REQUIRED) boolean bot,
        @Schema(description = "註冊時間", requiredMode = REQUIRED) Instant createdAt) {

    public static AdminPlayerResponse of(User user, long balance) {
        return new AdminPlayerResponse(user.getId(), user.getUsername(), user.getNickname(), balance,
                user.isDisabled(), user.getDisabledAt(), user.isBot(), user.getCreatedAt());
    }
}
