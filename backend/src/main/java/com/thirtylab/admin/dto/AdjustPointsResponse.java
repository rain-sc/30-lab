package com.thirtylab.admin.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

public record AdjustPointsResponse(
        @Schema(description = "調整後的餘額", requiredMode = REQUIRED) long balance,
        @Schema(description = "這次的流水", requiredMode = REQUIRED) AdminWalletTransactionResponse transaction) {
}
