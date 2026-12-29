package com.thirtylab.admin.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/** 後台的玩家詳情 */
public record AdminPlayerDetailResponse(
        @Schema(requiredMode = REQUIRED) AdminPlayerResponse player,
        @Schema(description = "目前有登入中的 session", requiredMode = REQUIRED) boolean online,
        @Schema(description = "累計注單數", requiredMode = REQUIRED) long tickets,
        @Schema(description = "累計投注額", requiredMode = REQUIRED) long betAmount,
        @Schema(description = "累計獎金（已判獎）", requiredMode = REQUIRED) long payout,
        @Schema(description = "最後一次下注", requiredMode = NOT_REQUIRED, nullable = true) Instant lastBetAt) {
}
