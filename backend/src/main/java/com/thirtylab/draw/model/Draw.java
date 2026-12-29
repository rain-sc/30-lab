package com.thirtylab.draw.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;


@Getter
@Setter
@NoArgsConstructor
@Document("draws")
public class Draw {
    @Id
    private String id;

    @Indexed(unique = true)
    private String drawNo;

    private DrawStatus status;

    private Instant openAt;

    @Indexed
    private Instant drawAt;

    private Instant closeAt;

    private List<Integer> numbers;

    private Integer specialNumber;

    /** true = 號碼是後台指定的（只有本機 / 測試環境才能指定，見 DrawOverrideService）；隨機開出的是 null */
    private Boolean manualNumbers;

    private Instant drawnAt;

    private Long poolAmount;

    private Integer jackpotWinners;

    private Long jackpotRollover;

    private PrizeSummary prizeSummary;

    private Instant settledAt;

    /** 開放下注那一刻的遊戲設定版本：這一期的下注上限、結算獎金都照這個版本。這個欄位加上去之前的期數是 null（= version 1） */
    private Integer settingsVersion;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

}
