package com.thirtylab.common;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 產生 CSV（RFC 4180）。給 Excel 打開用：
 * <ul>
 *   <li>開頭加 UTF-8 BOM，Excel 才會用 UTF-8 讀，中文不會亂碼</li>
 *   <li>換行用 \r\n；含逗號、雙引號、換行的欄位用雙引號包起來，裡面的雙引號變成兩個</li>
 *   <li><b>CSV 公式注入</b>：文字欄位開頭是 = + - @ Tab CR 時，前面加一個單引號，
 *       不然 Excel 會把「=HYPERLINK(...)」這種暱稱當成公式執行。數字不處理（負數本來就是 - 開頭）</li>
 *   <li>時間轉成指定時區的「yyyy-MM-dd HH:mm:ss」</li>
 * </ul>
 */
public final class CsvWriter {

    private static final byte[] UTF8_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final StringBuilder sb = new StringBuilder();
    private final ZoneId zone;

    public CsvWriter(ZoneId zone) {
        this.zone = zone;
    }

    public CsvWriter row(List<?> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(cell(cells.get(i)));
        }
        sb.append("\r\n");
        return this;
    }

    public byte[] toBytes() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(UTF8_BOM);
        out.writeBytes(sb.toString().getBytes(StandardCharsets.UTF_8));
        return out.toByteArray();
    }

    String cell(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        if (value instanceof Instant instant) {
            return TIME.format(instant.atZone(zone));
        }
        if (value instanceof Enum<?> e) {
            return e.name();
        }
        return quote(guardFormula(value.toString()));
    }

    static String guardFormula(String s) {
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) {
            return "'" + s;
        }
        return s;
    }

    static String quote(String s) {
        if (s.indexOf(',') < 0 && s.indexOf('"') < 0 && s.indexOf('\n') < 0 && s.indexOf('\r') < 0) {
            return s;
        }
        return '"' + s.replace("\"", "\"\"") + '"';
    }
}
