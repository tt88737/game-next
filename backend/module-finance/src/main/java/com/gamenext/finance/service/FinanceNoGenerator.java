package com.gamenext.finance.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * 业务单号与账变流水号生成器。
 */
public final class FinanceNoGenerator {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private FinanceNoGenerator() {
    }

    public static String nextNo(String prefix) {
        String ts = LocalDateTime.now(ZoneOffset.UTC).format(FORMATTER);
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        return prefix + ts + suffix;
    }
}
