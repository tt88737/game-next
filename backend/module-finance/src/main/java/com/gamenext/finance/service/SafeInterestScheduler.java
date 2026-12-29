package com.gamenext.finance.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Map;

/**
 * 保险箱每日派息定时调度器。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SafeInterestScheduler {

    private final SafeService safeService;

    @Scheduled(cron = "0 5 0 * * *", zone = "UTC")
    public void tick() {
        try {
            Map<String, Object> result = settleDailyInterest();
            log.info("保险箱每日派息完成: {}", result);
        } catch (Exception ex) {
            log.error("保险箱每日派息异常", ex);
        }
    }

    public Map<String, Object> settleDailyInterest() {
        Map<String, Object> result = safeService.settleDailyInterest();
        return result != null ? result : Collections.emptyMap();
    }
}
