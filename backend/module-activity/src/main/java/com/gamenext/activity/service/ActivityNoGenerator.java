package com.gamenext.activity.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

public final class ActivityNoGenerator {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private ActivityNoGenerator() {
    }

    public static String nextNo(String prefix) {
        String ts = LocalDateTime.now(ZoneOffset.UTC).format(TS_FMT);
        int rand = ThreadLocalRandom.current().nextInt(100000, 999999);
        return prefix + ts + rand;
    }
}
