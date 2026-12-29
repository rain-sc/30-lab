package com.thirtylab.admin.dto;

import com.thirtylab.wallet.model.WalletTransaction;
import com.thirtylab.wallet.model.WalletTransactionType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/** 後台看的積分流水（比玩家看到的多了 id、note） */
public record AdminWalletTransactionResponse(
        @Schema(requiredMode = REQUIRED) String id,
        @Schema(requiredMode = REQUIRED) WalletTransactionType type,
        @Schema(description = "變動金額，收入為正、支出為負", requiredMode = REQUIRED) long amount,
        @Schema(description = "變動後的餘額", requiredMode = REQUIRED) long balanceAfter,
        @Schema(description = "關聯的資料：註冊贈送是使用者 id、下注 / 派彩是注單 id、每日簽到是日期、調整是 requestId", requiredMode = REQUIRED) String refId,
        @Schema(description = "調整積分的原因（其他種類是 null）", requiredMode = NOT_REQUIRED, nullable = true) String note,
        @Schema(requiredMode = REQUIRED) Instant createdAt) {

    public static AdminWalletTransactionResponse from(WalletTransaction tx) {
        return new AdminWalletTransactionResponse(tx.getId(), tx.getType(), tx.getAmount(), tx.getBalanceAfter(),
                tx.getRefId(), tx.getNote(), tx.getCreatedAt());
    }
}
