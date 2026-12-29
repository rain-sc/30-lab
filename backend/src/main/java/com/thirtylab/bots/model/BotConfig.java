package com.thirtylab.bots.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/** 機器人的開關和數量（整個系統一筆，_id = "main"）。存在資料庫：後端重啟後照原本的狀態繼續 */
@Getter
@Setter
@NoArgsConstructor
@Document("bot_config")
public class BotConfig {

    public static final String ID = "main";
    public static final int DEFAULT_COUNT = 20;
    public static final int MAX_COUNT = 100;

    @Id
    private String id = ID;

    private boolean enabled;

    /** 機器人數量：用 bot_001 ～ bot_{count} */
    private int count = DEFAULT_COUNT;

    private Instant updatedAt;

    private String updatedBy;
}
