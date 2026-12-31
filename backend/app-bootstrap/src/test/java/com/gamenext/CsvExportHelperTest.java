package com.gamenext;

import com.gamenext.common.export.CsvExportHelper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class CsvExportHelperTest {

    @Test
    void formulaInjectionShouldBeNeutralized() {
        assertEquals("'=cmd|' /C calc'!A0", CsvExportHelper.neutralizeFormula("=cmd|' /C calc'!A0"));
        assertEquals("'+cmd|'/C calc'!A0", CsvExportHelper.neutralizeFormula("+cmd|'/C calc'!A0"));
        assertEquals("'-cmd|'/C calc'!A0", CsvExportHelper.neutralizeFormula("-cmd|'/C calc'!A0"));
        assertEquals("'@SUM(A1:A2)", CsvExportHelper.neutralizeFormula("@SUM(A1:A2)"));
        assertEquals("'\t=1+1", CsvExportHelper.neutralizeFormula("\t=1+1"));
        assertEquals("'\r=1+1", CsvExportHelper.neutralizeFormula("\r=1+1"));
        assertEquals("'\n=1+1", CsvExportHelper.neutralizeFormula("\n=1+1"));
        assertEquals("'\t+1", CsvExportHelper.neutralizeFormula("\t+1"));
        assertEquals("'  =cmd|'/C calc'!A0", CsvExportHelper.neutralizeFormula("  =cmd|'/C calc'!A0"));

        // 纯数值不应被误转义
        assertEquals("-123.45", CsvExportHelper.neutralizeFormula("-123.45"));
        assertEquals("-100.00", CsvExportHelper.neutralizeFormula("-100.00"));
        assertEquals("+50.00", CsvExportHelper.neutralizeFormula("+50.00"));
        assertEquals("100", CsvExportHelper.neutralizeFormula("100"));
        assertEquals("hello", CsvExportHelper.neutralizeFormula("hello"));
    }

    @Test
    void sanitizeCellShouldQuoteCommaAndQuotes() {
        assertEquals("\"'=cmd|' /C calc'!A0,1\"", CsvExportHelper.sanitizeCell("=cmd|' /C calc'!A0,1"));
        assertEquals("\"a\"\"b\"", CsvExportHelper.sanitizeCell("a\"b"));
    }

    @Test
    void writeBatchedCsvShouldIncludeUtf8BomAndEnforceMaxRowLimit() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        int totalSource = 10_050;
        CsvExportHelper.writeBatchedCsv(
                response,
                "test_export.csv",
                List.of("ID", "Payload"),
                CsvExportHelper.MAX_EXPORT_ROWS,
                CsvExportHelper.DEFAULT_BATCH_SIZE,
                pageNo -> {
                    int from = (int) ((pageNo - 1) * CsvExportHelper.DEFAULT_BATCH_SIZE);
                    if (from >= totalSource) {
                        return List.of();
                    }
                    int to = Math.min(from + CsvExportHelper.DEFAULT_BATCH_SIZE, totalSource);
                    return IntStream.range(from, to).boxed().toList();
                },
                idx -> List.of(idx, idx == 0 ? "=cmd|' /C calc'!A0" : "row-" + idx)
        );

        assertEquals("true", response.getHeader(CsvExportHelper.HEADER_TRUNCATED));
        assertEquals("10000", response.getHeader(CsvExportHelper.HEADER_TOTAL));

        byte[] bytes = response.getContentAsByteArray();
        assertTrue(bytes.length > 3);
        assertEquals(bytes.length, response.getContentLengthLong());
        assertEquals(String.valueOf(bytes.length), response.getHeader("Content-Length"));
        // UTF-8 BOM: EF BB BF
        assertEquals((byte) 0xEF, bytes[0]);
        assertEquals((byte) 0xBB, bytes[1]);
        assertEquals((byte) 0xBF, bytes[2]);

        String content = new String(bytes, StandardCharsets.UTF_8);
        assertTrue(content.contains("'=cmd|' /C calc'!A0"));
        String[] lines = content.split("\n");
        // 1 header + 10000 data rows
        assertEquals(10_001, lines.length);
    }

    @Test
    void writeBatchedCsvShouldNotSetDownloadHeadersWhenFetcherFails() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertThrows(IllegalStateException.class, () -> CsvExportHelper.writeBatchedCsv(
                response,
                "failed_export.csv",
                List.of("ID"),
                pageNo -> {
                    throw new IllegalStateException("DB error");
                },
                List::of
        ));
        assertNull(response.getContentType());
        assertNull(response.getHeader("Content-Disposition"));
        assertNull(response.getHeader(CsvExportHelper.HEADER_TOTAL));
        assertNull(response.getHeader(CsvExportHelper.HEADER_TRUNCATED));
    }

    @Test
    void maskingAndTimezoneFormattingShouldWork() {
        assertEquals("138****5678", CsvExportHelper.maskPhone("13812345678"));
        assertEquals("al***@example.com", CsvExportHelper.maskEmail("alice.bob@example.com"));
        LocalDateTime utc = LocalDateTime.of(2026, 12, 31, 10, 0, 0);
        assertEquals("2026-12-31 18:00:00", CsvExportHelper.formatTime(utc, ZoneId.of("Asia/Shanghai")));
    }
}
