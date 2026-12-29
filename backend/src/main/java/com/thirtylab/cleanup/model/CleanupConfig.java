package com.thirtylab.cleanup.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/** 資料清理的設定和最後一次執行的結果（整個系統一筆，_id = "main"）。從沒設定過就用這裡的預設值 */
@Getter
@Setter
@NoArgsConstructor
@Document("cleanup_config")
public class CleanupConfig {

    public static final String ID = "main";
    public static final int MIN_RETENTION_DAYS = 7;
    public static final int MAX_RETENTION_DAYS = 365;
    public static final int MIN_THRESHOLD = 50;
    public static final int MAX_THRESHOLD = 95;
    public static final int MIN_QUOTA_MB = 100;
    public static final int MAX_QUOTA_MB = 1_000_000;

    @Id
    private String id = ID;

    /** 開著：每小時檢查一次用量，超過門檻就自動清 */
    private boolean autoEnabled = true;

    /** 機器人的注單、下注 / 派彩流水保留幾天（最少 7 天：週排行榜要用） */
    private int retentionDays = 14;

    /** 用量到容量的幾 % 開始自動清 */
    private int thresholdPercent = 80;

    /** 資料庫容量（MB）：Atlas 免費版是 512 */
    private int quotaMb = 512;

    private Instant updatedAt;

    private String updatedBy;

    private CleanupRun lastRun;
}
