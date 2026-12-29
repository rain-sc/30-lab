package com.thirtylab.common;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CsvWriterTest {

    private final CsvWriter csv = new CsvWriter(ZoneId.of("Asia/Taipei"));

    @Test
    void startsWithBomAndUsesCrlf() {
        byte[] bytes = new CsvWriter(ZoneId.of("UTC")).row(List.of("a", "b")).row(List.of(1, 2)).toBytes();

        assertThat(Arrays.copyOfRange(bytes, 0, 3)).containsExactly(0xEF, 0xBB, 0xBF);
        assertThat(new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8)).isEqualTo("a,b\r\n1,2\r\n");
    }

    @Test
    void quotesCommasQuotesAndNewlines() {
        assertThat(csv.cell("小美, VIP")).isEqualTo("\"小美, VIP\"");
        assertThat(csv.cell("say \"hi\"")).isEqualTo("\"say \"\"hi\"\"\"");
        assertThat(csv.cell("line1\nline2")).isEqualTo("\"line1\nline2\"");
        assertThat(csv.cell("plain")).isEqualTo("plain");
    }

    @Test
    void guardsAgainstFormulaInjectionInTextOnly() {
        assertThat(csv.cell("=HYPERLINK(\"http://x\")")).isEqualTo("\"'=HYPERLINK(\"\"http://x\"\")\"");
        assertThat(csv.cell("+1")).isEqualTo("'+1");
        assertThat(csv.cell("-abc")).isEqualTo("'-abc");
        assertThat(csv.cell("@SUM(A1)")).isEqualTo("'@SUM(A1)");
        // 數字照原樣（負數本來就是 - 開頭）
        assertThat(csv.cell(-200L)).isEqualTo("-200");
    }

    @Test
    void formatsValuesByType() {
        assertThat(csv.cell(null)).isEmpty();
        assertThat(csv.cell(true)).isEqualTo("true");
        assertThat(csv.cell(Instant.parse("2026-12-28T17:00:00Z"))).isEqualTo("2026-12-29 01:00:00");
        assertThat(csv.cell(java.time.DayOfWeek.MONDAY)).isEqualTo("MONDAY");
    }
}
