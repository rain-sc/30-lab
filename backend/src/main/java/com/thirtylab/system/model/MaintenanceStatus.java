package com.thirtylab.system.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/** 維護模式：整個系統只有一筆（_id = "maintenance"）。開啟時只停止下注，開獎、結算、派彩照常 */
@Getter
@Setter
@NoArgsConstructor
@Document("system_status")
public class MaintenanceStatus {

    public static final String ID = "maintenance";

    @Id
    private String id = ID;

    private boolean enabled;

    /** 給玩家看的說明（中文）；空的時候遊戲端顯示預設文字 */
    private String messageZh;

    /** 英文；空的時候遊戲端顯示中文 */
    private String messageEn;

    private Instant updatedAt;

    private String updatedBy;
}
