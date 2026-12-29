package com.thirtylab.draw.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

/**
 * 後台指定的開獎號碼（只有本機 / 測試環境：app.draw.manual-numbers-enabled=true）。_id 是期號。
 * 開獎時有這一期的指定就用指定的號碼，否則照常隨機。功能關掉時資料庫裡就算有也不會用。
 */
@Getter
@Setter
@NoArgsConstructor
@Document("draw_overrides")
public class DrawOverride {

    @Id
    private String drawNo;

    /** 6 個正碼，由小到大 */
    private List<Integer> numbers;

    private Integer specialNumber;

    private Instant createdAt;

    private String createdBy;
}
