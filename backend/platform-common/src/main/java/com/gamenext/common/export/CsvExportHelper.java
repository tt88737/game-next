package com.gamenext.common.export;

import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.regex.Pattern;

/**
 * 服务端流式 CSV 导出助手：
 * - UTF-8 BOM 头，确保 Excel 打开中文不乱码
 * - 500 行分批流式写入
 * - 按站点时区格式化 UTC 时间
 * - CSV 公式注入防护（=, +, -, @, \t, \r 开头的非纯数值前置单引号）
 * - 单次导出上限 10000 行，并写入 X-Export-Truncated / X-Export-Total 响应头
 */
@Slf4j
public final class CsvExportHelper {

    public static final int DEFAULT_BATCH_SIZE = 500;
    public static final int MAX_EXPORT_ROWS = 10_000;
    public static final String HEADER_TRUNCATED = "X-Export-Truncated";
    public static final String HEADER_TOTAL = "X-Export-Total";

    private static final DateTimeFormatter DISPLAY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Pattern PURE_NUMBER_PATTERN = Pattern.compile("^[+-]?\\d+(\\.\\d+)?([eE][+-]?\\d+)?$");

    private CsvExportHelper() {
    }

    /**
     * 安全转义单个单元格：防 CSV 公式注入 + RFC 4180 引号转义。
     */
    public static String sanitizeCell(Object rawValue) {
        if (rawValue == null) {
            return "";
        }
        String str = String.valueOf(rawValue);
        if (str.isEmpty()) {
            return "";
        }
        str = neutralizeFormula(str);
        if (str.indexOf(',') >= 0 || str.indexOf('"') >= 0 || str.indexOf('\n') >= 0 || str.indexOf('\r') >= 0) {
            return "\"" + str.replace("\"", "\"\"") + "\"";
        }
        return str;
    }

    /**
     * 对以 \t/\r/\n 开头，或跳过前导空白后以 =、+、-、@ 开头的非纯数值字符串前置单引号，防止 Excel/WPS 公式注入。
     */
    public static String neutralizeFormula(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        char first = value.charAt(0);
        if (first == '\t' || first == '\r' || first == '\n') {
            return "'" + value;
        }
        int idx = 0;
        while (idx < value.length() && Character.isWhitespace(value.charAt(idx))) {
            idx++;
        }
        if (idx >= value.length()) {
            return value;
        }
        char firstNonWs = value.charAt(idx);
        if (firstNonWs == '=' || firstNonWs == '+' || firstNonWs == '-' || firstNonWs == '@') {
            if ((firstNonWs == '+' || firstNonWs == '-') && PURE_NUMBER_PATTERN.matcher(value.trim()).matches()) {
                return value;
            }
            return "'" + value;
        }
        return value;
    }

    /**
     * 格式化 UTC LocalDateTime 为目标站点时区字符串。
     */
    public static String formatTime(LocalDateTime utcTime, ZoneId siteZone) {
        if (utcTime == null) {
            return "";
        }
        ZoneId targetZone = siteZone != null ? siteZone : ZoneOffset.UTC;
        ZonedDateTime zdt = utcTime.atZone(ZoneOffset.UTC).withZoneSameInstant(targetZone);
        return DISPLAY_FMT.format(zdt);
    }

    public static ZoneId resolveZoneId(String timezone) {
        if (!StringUtils.hasText(timezone)) {
            return ZoneOffset.UTC;
        }
        try {
            return ZoneId.of(timezone.trim());
        } catch (Exception ex) {
            return ZoneOffset.UTC;
        }
    }

    public static String maskPhone(String phone) {
        if (!StringUtils.hasText(phone)) {
            return "";
        }
        String p = phone.trim();
        if (p.length() <= 4) {
            return "****";
        }
        if (p.length() <= 7) {
            return p.substring(0, 2) + "***" + p.substring(p.length() - 2);
        }
        return p.substring(0, 3) + "****" + p.substring(p.length() - 4);
    }

    public static String maskEmail(String email) {
        if (!StringUtils.hasText(email)) {
            return "";
        }
        String e = email.trim();
        int at = e.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        String local = e.substring(0, at);
        String domain = e.substring(at);
        if (local.length() <= 2) {
            return local.charAt(0) + "***" + domain;
        }
        return local.substring(0, 2) + "***" + domain;
    }

    /**
     * 分批流式写出 CSV 响应。
     *
     * @param response    HTTP 响应
     * @param filename    文件名（不含路径，建议 .csv 结尾）
     * @param headers     表头列名
     * @param pageFetcher 入参为从 1 开始的页码（每页 500 行），返回当前页记录列表
     * @param rowMapper   将单条记录映射为列值数组
     */
    public static <T> void writeBatchedCsv(HttpServletResponse response,
                                           String filename,
                                           List<String> headers,
                                           LongFunction<List<T>> pageFetcher,
                                           Function<T, List<?>> rowMapper) throws IOException {
        writeBatchedCsv(response, filename, headers, MAX_EXPORT_ROWS, DEFAULT_BATCH_SIZE, pageFetcher, rowMapper);
    }

    /**
     * 支持自定义最大行数和批大小的分批流式写出（便于单元测试验证截断逻辑）。
     */
    public static <T> void writeBatchedCsv(HttpServletResponse response,
                                           String filename,
                                           List<String> headers,
                                           int maxRows,
                                           int batchSize,
                                           LongFunction<List<T>> pageFetcher,
                                           Function<T, List<?>> rowMapper) throws IOException {
        // O(1) 堆内存真流式导出：先写入临时文件（16KB 缓冲），完整关闭后再设置下载响应头与 Content-Length 并流式回写，
        // 避免 pageFetcher/rowMapper 抛异常时将错误 JSON 误标记为 CSV 附件下载
        int written = 0;
        boolean truncated = false;
        long pageNo = 1;
        int safeBatch = Math.max(1, batchSize);
        int safeMax = Math.max(1, maxRows);
        Path tempFile = Files.createTempFile("gn-csv-", ".csv");
        try {
            try (BufferedWriter writer = new BufferedWriter(
                    new OutputStreamWriter(Files.newOutputStream(tempFile), StandardCharsets.UTF_8), 16 * 1024)) {
                writer.write('\uFEFF');
                appendRow(writer, headers);

                while (true) {
                    List<T> batch = pageFetcher.apply(pageNo);
                    if (batch == null || batch.isEmpty()) {
                        break;
                    }
                    for (T item : batch) {
                        if (written >= safeMax) {
                            truncated = true;
                            break;
                        }
                        appendRow(writer, rowMapper.apply(item));
                        written++;
                    }
                    if (truncated) {
                        break;
                    }
                    if (batch.size() < safeBatch) {
                        break;
                    }
                    // 若刚好到达 safeMax，额外探测下一页是否有更多数据
                    if (written == safeMax) {
                        List<T> probe = pageFetcher.apply(pageNo + 1);
                        if (probe != null && !probe.isEmpty()) {
                            truncated = true;
                        }
                        break;
                    }
                    pageNo++;
                }
            }

            long contentLength = Files.size(tempFile);
            String safeFile = StringUtils.hasText(filename) ? filename : "export.csv";
            String encoded = URLEncoder.encode(safeFile, StandardCharsets.UTF_8).replace("+", "%20");
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType("text/csv; charset=UTF-8");
            response.setHeader("Content-Disposition", "attachment; filename=\"" + encoded + "\"; filename*=UTF-8''" + encoded);
            response.setHeader("Access-Control-Expose-Headers", "Content-Disposition, " + HEADER_TRUNCATED + ", " + HEADER_TOTAL);
            response.setHeader(HEADER_TRUNCATED, String.valueOf(truncated));
            response.setHeader(HEADER_TOTAL, String.valueOf(written));
            response.setContentLengthLong(contentLength);

            OutputStream out = response.getOutputStream();
            Files.copy(tempFile, out);
            out.flush();
        } finally {
            try {
                Files.deleteIfExists(tempFile);
            } catch (IOException ex) {
                log.warn("清理 CSV 导出临时文件失败: path={}, err={}", tempFile, ex.getMessage());
            }
        }
    }

    /**
     * 基于已有全量列表（如黑名单等中小数据集）流式写出 CSV。
     */
    public static <T> void writeListCsv(HttpServletResponse response,
                                        String filename,
                                        List<String> headers,
                                        List<T> allRows,
                                        Function<T, List<?>> rowMapper) throws IOException {
        List<T> safeRows = allRows == null ? List.of() : allRows;
        writeBatchedCsv(
                response,
                filename,
                headers,
                MAX_EXPORT_ROWS,
                DEFAULT_BATCH_SIZE,
                pageNo -> {
                    int from = (int) ((pageNo - 1) * DEFAULT_BATCH_SIZE);
                    if (from >= safeRows.size()) {
                        return List.of();
                    }
                    int to = Math.min(from + DEFAULT_BATCH_SIZE, safeRows.size());
                    return safeRows.subList(from, to);
                },
                rowMapper
        );
    }

    private static void appendRow(BufferedWriter writer, List<?> values) throws IOException {
        if (values == null || values.isEmpty()) {
            writer.write('\n');
            return;
        }
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                writer.write(',');
            }
            writer.write(sanitizeCell(values.get(i)));
        }
        writer.write('\n');
    }
}
