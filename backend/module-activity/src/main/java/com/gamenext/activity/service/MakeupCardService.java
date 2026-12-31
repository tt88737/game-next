package com.gamenext.activity.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.activity.entity.ActMakeupCardLog;
import com.gamenext.activity.mapper.ActMakeupCardLogMapper;
import com.gamenext.common.api.MakeupCardApi;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.event.RechargeApprovedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 补签卡业务服务：
 * - 监听 RechargeApprovedEvent（AFTER_COMMIT + 独立事务），达标幂等赠卡
 * - 在签到补签事务内原子优先扣卡（后续事务失败则自动回滚，绝不误扣）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MakeupCardService {

    private static final BigDecimal DEFAULT_MIN_RECHARGE = new BigDecimal("200.00");
    private static final int DEFAULT_DAILY_LIMIT = 1;
    private static final long DEFAULT_SCORE_COST = 50L;

    private final ActMakeupCardLogMapper makeupCardLogMapper;
    private final MakeupCardApi makeupCardApi;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final PlatformTransactionManager transactionManager;
    private final JdbcTemplate jdbcTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRechargeApproved(RechargeApprovedEvent event) {
        if (event == null || event.userId() == null || event.amount() == null || event.orderNo() == null) {
            return;
        }
        try {
            grantCardOnRecharge(event.userId(), event.orderNo(), event.amount(), LocalDateTime.now(ZoneOffset.UTC));
        } catch (Exception ex) {
            log.warn("充值达标赠送补签卡异常: userId={}, orderNo={}, err={}",
                    event.userId(), event.orderNo(), ex.getMessage());
        }
    }

    /**
     * 在独立事务中幂等发放补签卡。返回是否成功发放。
     */
    public boolean grantCardOnRecharge(Long userId, String orderNo, BigDecimal amount, LocalDateTime nowUtc) {
        BigDecimal minRecharge = getMinRecharge();
        int dailyLimit = getDailyLimit();
        if (dailyLimit <= 0 || amount == null || amount.compareTo(minRecharge) < 0) {
            return false;
        }

        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        try {
            Boolean granted = txTemplate.execute(status -> {
                // 先锁定会员行（MySQL 8 / H2 2.x 均支持 FOR UPDATE），消除不同充值单并发检查 dailyLimit 的竞态
                jdbcTemplate.query("SELECT id FROM member_user WHERE id = ? FOR UPDATE", rs -> null, userId);

                long grantedToday = countGrantedOnDay(userId, nowUtc.toLocalDate());
                if (grantedToday >= dailyLimit) {
                    return false;
                }
                // 先插幂等流水（uk_makeup_card_biz 唯一键挡同单号并发重放），再原子 +1
                ActMakeupCardLog logEntity = new ActMakeupCardLog();
                logEntity.setUserId(userId);
                logEntity.setBizType(ActMakeupCardLog.BIZ_RECHARGE_GIFT);
                logEntity.setBizKey(orderNo);
                logEntity.setDelta(1);
                logEntity.setBalanceAfter(makeupCardApi.getCardBalance(userId) + 1);
                logEntity.setRemark("单笔充值达标赠送补签卡：" + orderNo);
                logEntity.setCreateTime(nowUtc);
                makeupCardLogMapper.insert(logEntity);

                int newBalance = makeupCardApi.incrementCards(userId, 1);
                if (logEntity.getBalanceAfter() == null || logEntity.getBalanceAfter() != newBalance) {
                    logEntity.setBalanceAfter(newBalance);
                    makeupCardLogMapper.updateById(logEntity);
                }
                return true;
            });
            return Boolean.TRUE.equals(granted);
        } catch (DuplicateKeyException ex) {
            log.info("补签卡赠卡幂等命中，跳过重复发放: userId={}, orderNo={}", userId, orderNo);
            return false;
        }
    }

    /**
     * 在当前事务内尝试原子扣减 1 张补签卡并写入流水。
     * 若余额充足返回 true，不足返回 false。若外层事务后续回滚，扣卡与流水会同步回滚。
     */
    public boolean tryConsumeOneCardInCurrentTx(Long userId, String orderNo, LocalDateTime nowUtc) {
        Integer after = makeupCardApi.deductOneCardIfSufficient(userId);
        if (after == null) {
            return false;
        }
        ActMakeupCardLog logEntity = new ActMakeupCardLog();
        logEntity.setUserId(userId);
        logEntity.setBizType(ActMakeupCardLog.BIZ_CHECK_IN_MAKEUP);
        logEntity.setBizKey(orderNo);
        logEntity.setDelta(-1);
        logEntity.setBalanceAfter(after);
        logEntity.setRemark("签到补签消耗补签卡：" + orderNo);
        logEntity.setCreateTime(nowUtc);
        makeupCardLogMapper.insert(logEntity);
        return true;
    }

    public Map<String, Object> getCardInfo(Long userId, LocalDate todayUtc) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("makeupCards", makeupCardApi.getCardBalance(userId));
        info.put("makeupScoreCost", getMakeupScoreCost());
        info.put("makeupCardMinRecharge", getMinRecharge());
        info.put("makeupCardDailyLimit", getDailyLimit());
        info.put("makeupCardGrantedToday", countGrantedOnDay(userId, todayUtc));
        return info;
    }

    public long countGrantedOnDay(Long userId, LocalDate dayUtc) {
        LocalDateTime start = dayUtc.atStartOfDay();
        LocalDateTime end = dayUtc.plusDays(1).atStartOfDay();
        Long cnt = makeupCardLogMapper.selectCount(
                new LambdaQueryWrapper<ActMakeupCardLog>()
                        .eq(ActMakeupCardLog::getUserId, userId)
                        .eq(ActMakeupCardLog::getBizType, ActMakeupCardLog.BIZ_RECHARGE_GIFT)
                        .ge(ActMakeupCardLog::getCreateTime, start)
                        .lt(ActMakeupCardLog::getCreateTime, end)
        );
        return cnt == null ? 0L : cnt;
    }

    public BigDecimal getMinRecharge() {
        BigDecimal val = sysConfigQueryApi.getDecimal("checkin_makeup_card_min_recharge", DEFAULT_MIN_RECHARGE);
        return (val == null || val.compareTo(BigDecimal.ZERO) <= 0) ? DEFAULT_MIN_RECHARGE : val;
    }

    public int getDailyLimit() {
        BigDecimal val = sysConfigQueryApi.getDecimal("checkin_makeup_card_daily_limit", BigDecimal.valueOf(DEFAULT_DAILY_LIMIT));
        return val == null ? DEFAULT_DAILY_LIMIT : Math.max(val.intValue(), 0);
    }

    public long getMakeupScoreCost() {
        BigDecimal val = sysConfigQueryApi.getDecimal("checkin_makeup_score_cost", BigDecimal.valueOf(DEFAULT_SCORE_COST));
        return (val == null || val.longValue() <= 0) ? DEFAULT_SCORE_COST : val.longValue();
    }
}
