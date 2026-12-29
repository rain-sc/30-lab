package com.thirtylab.cleanup.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/**
 * 資料庫用量（MongoDB dbStats）。usedBytes = dataSize + indexSize（未壓縮，是比較保守的算法；可以跟 Atlas 介面上的數字對照）；
 * storageSize 是壓縮後實際佔的磁碟，刪資料後不會馬上變小（空間會留著給之後寫入用）。
 */
public record DbUsage(
        @Schema(description = "資料大小（未壓縮）", requiredMode = REQUIRED) long dataSize,
        @Schema(description = "索引大小", requiredMode = REQUIRED) long indexSize,
        @Schema(description = "磁碟上的大小（壓縮後）", requiredMode = REQUIRED) long storageSize,
        @Schema(description = "用量 = dataSize + indexSize", requiredMode = REQUIRED) long usedBytes,
        @Schema(description = "容量（設定的 quotaMb）", requiredMode = REQUIRED) long quotaBytes,
        @Schema(description = "用量佔容量的 %，小數 1 位", requiredMode = REQUIRED) double percent,
        @Schema(description = "各集合，由大到小", requiredMode = REQUIRED) List<CollectionUsage> collections) {

    public record CollectionUsage(
            @Schema(requiredMode = REQUIRED) String name,
            @Schema(description = "筆數（估計值）", requiredMode = REQUIRED) long count,
            @Schema(description = "資料大小；查不到是 null", requiredMode = NOT_REQUIRED, nullable = true) Long size,
            @Schema(description = "索引大小；查不到是 null", requiredMode = NOT_REQUIRED, nullable = true) Long indexSize) {
    }
}
