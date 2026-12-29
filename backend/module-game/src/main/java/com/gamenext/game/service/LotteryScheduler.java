package com.gamenext.game.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 统一彩票引擎定时调度器（每秒驱动期号生成、提前 5s 封盘与到点自动开奖结算）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LotteryScheduler {

    private final LotteryEngineService lotteryEngineService;

    @Scheduled(fixedDelay = 1000)
    public void tick() {
        try {
            List<Long> dueIssueIds = lotteryEngineService.ensureIssuesAndFindDueToDraw();
            for (Long issueId : dueIssueIds) {
                try {
                    lotteryEngineService.drawAndSettleIssue(issueId);
                } catch (Exception ex) {
                    log.error("开奖结算异常 issueId={}", issueId, ex);
                }
            }
        } catch (Exception ex) {
            log.error("彩票调度巡检异常", ex);
        }
    }
}
