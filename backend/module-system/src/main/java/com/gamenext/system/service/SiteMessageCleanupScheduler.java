package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.system.entity.SysSiteMessage;
import com.gamenext.system.mapper.SysSiteMessageMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * 过期站内信定时清理调度器（清理 90 天前已读/已删站内信）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SiteMessageCleanupScheduler {

    private static final long RETENTION_DAYS = 90L;

    private final SysSiteMessageMapper messageMapper;

    @Scheduled(cron = "0 30 3 * * *", zone = "UTC")
    public void tick() {
        try {
            int deleted = cleanupExpiredMessages();
            if (deleted > 0) {
                log.info("清理过期站内信完成, deleted={}", deleted);
            }
        } catch (Exception ex) {
            log.error("清理过期站内信异常", ex);
        }
    }

    public int cleanupExpiredMessages() {
        LocalDateTime cutoff = LocalDateTime.now(ZoneOffset.UTC).minusDays(RETENTION_DAYS);
        return messageMapper.delete(
                new LambdaQueryWrapper<SysSiteMessage>()
                        .eq(SysSiteMessage::getIsRead, 1)
                        .lt(SysSiteMessage::getCreateTime, cutoff)
        );
    }
}
