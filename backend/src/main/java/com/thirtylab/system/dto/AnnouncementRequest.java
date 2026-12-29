package com.thirtylab.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/** 新增、修改公告都用這個（修改是整筆取代，不是 PATCH 部分欄位） */
public record AnnouncementRequest(
        @Schema(description = "標題（中文），去掉頭尾空白後 1–60 字", requiredMode = REQUIRED)
        @NotNull @Size(min = 1, max = 60) String titleZh,

        @Schema(description = "標題（英文），最多 60 字；空的就顯示中文", requiredMode = NOT_REQUIRED, nullable = true)
        @Size(max = 60) String titleEn,

        @Schema(description = "內容（中文，純文字），1–1000 字", requiredMode = REQUIRED)
        @NotNull @Size(min = 1, max = 1000) String contentZh,

        @Schema(description = "內容（英文），最多 1000 字", requiredMode = NOT_REQUIRED, nullable = true)
        @Size(max = 1000) String contentEn,

        @Schema(description = "開始顯示；不帶 = 現在", requiredMode = NOT_REQUIRED, nullable = true) Instant startAt,

        @Schema(description = "結束顯示（不含），要晚於 startAt（否則 40000）；不帶 = 沒有結束時間", requiredMode = NOT_REQUIRED, nullable = true)
        Instant endAt,

        @Schema(description = "置頂；不帶 = false", requiredMode = NOT_REQUIRED, nullable = true) Boolean pinned
) {
    public AnnouncementRequest {
        titleZh = strip(titleZh);
        titleEn = strip(titleEn);
        contentZh = strip(contentZh);
        contentEn = strip(contentEn);
        // 用 Boolean 不用 boolean：沒帶這個欄位時，Jackson 不會把 null 轉成 boolean，整個請求會變成 40000
        pinned = Boolean.TRUE.equals(pinned);
    }

    private static String strip(String s) {
        return s == null ? null : s.strip();
    }

    /** 審計日誌只記標題和時間，內容太長不記 */
    public Map<String, Object> auditDetail() {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("titleZh", titleZh);
        d.put("startAt", startAt == null ? null : startAt.toString());
        d.put("endAt", endAt == null ? null : endAt.toString());
        d.put("pinned", pinned);
        return d;
    }
}
