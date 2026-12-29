package com.thirtylab.system.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * 公告。內容是管理員輸入的文字，前端的 i18n 翻不了，所以中英各一份（英文可以留空，遊戲端就顯示中文）。
 * 在 [startAt, endAt) 之間顯示；endAt 是 null 表示沒有結束時間。
 */
@Getter
@Setter
@NoArgsConstructor
@Document("announcements")
@CompoundIndex(name = "startAt_endAt", def = "{ 'startAt': 1, 'endAt': 1 }")
public class Announcement {

    @Id
    private String id;

    private String titleZh;

    private String titleEn;

    private String contentZh;

    private String contentEn;

    private Instant startAt;

    private Instant endAt;

    /** 置頂：排在最前面 */
    private boolean pinned;

    private String createdBy;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;
}
