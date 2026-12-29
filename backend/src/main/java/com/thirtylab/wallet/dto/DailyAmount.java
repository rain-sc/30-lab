package com.thirtylab.wallet.dto;

import com.thirtylab.wallet.model.WalletTransactionType;

/** 某一天、某一種流水的金額加總（BET 是負數） */
public record DailyAmount(String date, WalletTransactionType type, long amount) {
}
