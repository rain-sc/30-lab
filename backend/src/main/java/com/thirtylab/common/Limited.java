package com.thirtylab.common;

import java.util.List;

/** 最多 limit 筆的查詢結果（匯出用）：rows 可能比 total 少，表示被截斷了 */
public record Limited<T>(List<T> rows, long total) {
}
