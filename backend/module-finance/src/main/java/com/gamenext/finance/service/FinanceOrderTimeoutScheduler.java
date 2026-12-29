package com.gamenext.finance.service;

import com.gamenext.finance.mapper.FinanceRechargeOrderMapper;
import com.gamenext.finance.mapper.FinanceWithdrawOrderMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * 财务订单超时处理定时调度器：
 * 1. 充值订单超过 expire_time 未支付自动关单
 * 2. 提现订单锁单超过 30 分钟仍未审核自动释放锁单人
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FinanceOrderTimeoutScheduler {

    private static final long WITHDRAW_LOCK_TIMEOUT_MINUTES = 30L;

    private final FinanceRechargeOrderMapper rechargeOrderMapper;
    private final FinanceWithdrawOrderMapper withdrawOrderMapper;

    @Scheduled(fixedDelay = 60_000L)
    public void tick() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        try {
            int closedRecharge = rechargeOrderMapper.closeExpiredPendingOrders(now);
            if (closedRecharge > 0) {
                log.info("充值过期自动关单数量: {}", closedRecharge);
            }
        } catch (Exception ex) {
            log.error("充值过期自动关单异常", ex);
        }

        try {
            LocalDateTime expireBefore = now.minusMinutes(WITHDRAW_LOCK_TIMEOUT_MINUTES);
            int releasedWithdraw = withdrawOrderMapper.releaseExpiredLocks(expireBefore);
            if (releasedWithdraw > 0) {
                log.info("提现锁单超时自动释放数量: {}", releasedWithdraw);
            }
        } catch (Exception ex) {
            log.error("提现锁单超时释放异常", ex);
        }
    }
}
