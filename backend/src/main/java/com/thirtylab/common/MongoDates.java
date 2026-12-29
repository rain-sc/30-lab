package com.thirtylab.common;

import org.bson.Document;

import java.time.ZoneId;

/** 聚合查詢裡跟日期有關的運算式 */
public final class MongoDates {

    private MongoDates() {
    }

    /**
     * {@code $dateToString}：把 UTC 的時間欄位轉成某個時區的日期字串 yyyy-MM-dd，給「依天分組」用。
     * 例：{@code dayOf("$createdAt", ZoneId.of("Asia/Taipei"))}
     */
    public static Document dayOf(String field, ZoneId zone) {
        return new Document("$dateToString", new Document()
                .append("format", "%Y-%m-%d")
                .append("date", field)
                .append("timezone", zone.getId()));
    }
}
