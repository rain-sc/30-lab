package com.thirtylab.wallet.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@Document("wallet_transactions")
@CompoundIndex(name = "type_refId", def = "{'type': 1, 'refId': 1}", unique = true)
@CompoundIndex(name = "userId_createdAt", def = "{'userId': 1, 'createdAt': -1}")
@CompoundIndex(name = "type_createdAt", def = "{'type': 1, 'createdAt': 1}")
public class WalletTransaction {

    @Id
    private String id;

    private String userId;

    private WalletTransactionType type;

    private long amount;

    private long balanceAfter;

    private String refId;

    /** 備註：後台調整積分的原因（其他種類是 null；不回傳給玩家） */
    private String note;

    @CreatedDate
    private Instant createdAt;
}
