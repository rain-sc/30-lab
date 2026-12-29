package com.thirtylab.system.dto;

import com.thirtylab.system.model.Announcement;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/** 公告（遊戲端、後台共用）。遊戲端依語系選 *Zh / *En，英文是 null 時顯示中文 */
public record AnnouncementResponse(
        @Schema(requiredMode = REQUIRED) String id,
        @Schema(requiredMode = REQUIRED) String titleZh,
        @Schema(requiredMode = NOT_REQUIRED, nullable = true) String titleEn,
        @Schema(description = "純文字（換行用 \\n），不是 HTML", requiredMode = REQUIRED) String contentZh,
        @Schema(requiredMode = NOT_REQUIRED, nullable = true) String contentEn,
        @Schema(description = "開始顯示", requiredMode = REQUIRED) Instant startAt,
        @Schema(description = "結束顯示（不含）；null = 沒有結束時間", requiredMode = NOT_REQUIRED, nullable = true) Instant endAt,
        @Schema(description = "置頂", requiredMode = REQUIRED) boolean pinned,
        @Schema(requiredMode = REQUIRED) Instant createdAt,
        @Schema(requiredMode = REQUIRED) Instant updatedAt) {

    public static AnnouncementResponse from(Announcement a) {
        return new AnnouncementResponse(a.getId(), a.getTitleZh(), a.getTitleEn(), a.getContentZh(), a.getContentEn(),
                a.getStartAt(), a.getEndAt(), a.isPinned(), a.getCreatedAt(), a.getUpdatedAt());
    }
}
