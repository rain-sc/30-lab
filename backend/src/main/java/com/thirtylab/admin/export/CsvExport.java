package com.thirtylab.admin.export;

import com.thirtylab.common.CsvWriter;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * 後台的 CSV 匯出。
 *
 * <p>i18n 原則上是前端的事，但 CSV 是檔案，前端沒辦法翻譯標題，所以這裡例外：依 lang 輸出中文或英文的欄位標題。
 * 欄位的值照 API 的代碼（SINGLE、PAID…），時間轉成 tz 的時區。
 */
public final class CsvExport {

    /** 一次最多匯出幾筆；超過只匯出前面這些，回應標頭 X-Export-Truncated: true */
    public static final int MAX_ROWS = 10_000;

    public static final String HEADER_TOTAL = "X-Export-Total";
    public static final String HEADER_ROWS = "X-Export-Rows";
    public static final String HEADER_TRUNCATED = "X-Export-Truncated";

    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm");

    private CsvExport() {
    }

    /** 欄位：中文標題、英文標題、怎麼從一列資料取值 */
    public record Column<T>(String zh, String en, Function<T, Object> value) {
        public static <T> Column<T> of(String zh, String en, Function<T, Object> value) {
            return new Column<>(zh, en, value);
        }
    }

    /** lang 是 en 開頭就用英文標題，其他（含不帶）用中文 */
    public static boolean english(String lang) {
        return lang != null && lang.toLowerCase(Locale.ROOT).startsWith("en");
    }

    /**
     * @param name  檔名開頭，例如 "tickets"
     * @param total 符合條件的總筆數（rows 可能因為 MAX_ROWS 被截斷）
     */
    public static <T> ResponseEntity<byte[]> response(String name, List<T> rows, long total, List<Column<T>> columns,
                                                      String lang, ZoneId zone) {
        boolean en = english(lang);
        CsvWriter csv = new CsvWriter(zone);
        csv.row(columns.stream().map(c -> en ? c.en() : c.zh()).toList());
        for (T row : rows) {
            csv.row(columns.stream().map(c -> c.value().apply(row)).toList());
        }
        String filename = name + "-" + FILE_TIME.format(Instant.now().atZone(zone)) + ".csv";
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                // 讓前端（axios）讀得到這幾個自訂標頭
                .header(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, String.join(",", HEADER_TOTAL, HEADER_ROWS, HEADER_TRUNCATED,
                        HttpHeaders.CONTENT_DISPOSITION))
                .header(HEADER_TOTAL, String.valueOf(total))
                .header(HEADER_ROWS, String.valueOf(rows.size()))
                .header(HEADER_TRUNCATED, String.valueOf(total > rows.size()))
                .body(csv.toBytes());
    }
}
