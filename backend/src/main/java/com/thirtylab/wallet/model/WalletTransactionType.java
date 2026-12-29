package com.thirtylab.wallet.model;

public enum WalletTransactionType {
    SIGNUP_BONUS,
    DAILY_BONUS,
    BET,
    PAYOUT,
    /** 後台手動調整（加或扣）；原因寫在 note */
    ADJUSTMENT
}
