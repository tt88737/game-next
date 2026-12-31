package com.gamenext.activity.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.activity.dto.FirstLossBackConfigDTO;
import com.gamenext.activity.dto.FirstLossBackInfoVO;
import com.gamenext.activity.entity.ActRewardClaim;
import com.gamenext.activity.mapper.ActRewardClaimMapper;
import com.gamenext.common.api.GameStatsQueryApi;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.SysConfigMutationApi;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.api.WalletQueryApi;
import com.gamenext.common.audit.AuditSnapshotContext;
import com.gamenext.common.audit.AuditSnapshotSanitizer;
import com.gamenext.common.audit.ConfigRollbackHandler;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.lock.DistributedLockHelper;
import com.gamenext.common.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class FirstRechargeLossBackService implements ConfigRollbackHandler {

    public static final String ACT_CODE_FIRST_LOSS_BACK = "FIRST_LOSS_BACK";
    private static final String PERIOD_ALL = "ALL";
    private static final BigDecimal DEFAULT_RATE = new BigDecimal("0.10");
    private static final BigDecimal DEFAULT_MAX = new BigDecimal("188.00");
    private static final BigDecimal DEFAULT_MIN_RECHARGE = new BigDecimal("100.00");
    private static final BigDecimal DEFAULT_MIN_LOSS = new BigDecimal("50.00");
    private static final BigDecimal DEFAULT_TURNOVER_MULT = BigDecimal.ONE;

    private final ActRewardClaimMapper rewardClaimMapper;
    private final WalletQueryApi walletQueryApi;
    private final WalletMutationApi walletMutationApi;
    private final GameStatsQueryApi gameStatsQueryApi;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final SysConfigMutationApi sysConfigMutationApi;
    private final MemberQueryApi memberQueryApi;
    private final JdbcTemplate jdbcTemplate;
    private final PlatformTransactionManager transactionManager;
    private final ObjectMapper objectMapper;
    private final DistributedLockHelper distributedLockHelper;

    public FirstLossBackConfigDTO getConfig() {
        return FirstLossBackConfigDTO.builder()
                .enabled(isConfigTrue("first_recharge_loss_back_enabled", true))
                .rate(getPositiveDecimal("first_recharge_loss_back_rate", DEFAULT_RATE))
                .maxAmount(getPositiveDecimal("first_recharge_loss_back_max", DEFAULT_MAX))
                .minRecharge(getNonNegativeDecimal("first_recharge_loss_back_min_recharge", DEFAULT_MIN_RECHARGE))
                .minLoss(getNonNegativeDecimal("first_recharge_loss_back_min_loss", DEFAULT_MIN_LOSS))
                .turnoverMultiplier(getNonNegativeDecimal("first_recharge_loss_back_turnover_multiplier", DEFAULT_TURNOVER_MULT))
                .autoPayoutEnabled(isConfigTrue("first_recharge_loss_back_auto_payout_enabled", true))
                .build();
    }

    @Transactional(rollbackFor = Exception.class)
    public FirstLossBackConfigDTO updateConfig(FirstLossBackConfigDTO req) {
        if (req == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "配置内容不能为空");
        }
        BigDecimal rate = req.getRate() == null ? DEFAULT_RATE : req.getRate().setScale(4, RoundingMode.HALF_UP);
        if (rate.compareTo(new BigDecimal("0.01")) < 0 || rate.compareTo(new BigDecimal("0.50")) > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "返还比例须在 0.01 ~ 0.50 之间");
        }
        BigDecimal maxAmt = req.getMaxAmount() == null ? DEFAULT_MAX : req.getMaxAmount().setScale(2, RoundingMode.HALF_UP);
        if (maxAmt.compareTo(BigDecimal.ONE) < 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "封顶金额须 >= 1");
        }
        BigDecimal minRecharge = req.getMinRecharge() == null ? DEFAULT_MIN_RECHARGE : req.getMinRecharge().setScale(2, RoundingMode.HALF_UP);
        if (minRecharge.compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "最低首充金额不能为负数");
        }
        BigDecimal minLoss = req.getMinLoss() == null ? DEFAULT_MIN_LOSS : req.getMinLoss().setScale(2, RoundingMode.HALF_UP);
        if (minLoss.compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "最低净亏损门槛不能为负数");
        }
        BigDecimal turnoverMult = req.getTurnoverMultiplier() == null ? DEFAULT_TURNOVER_MULT : req.getTurnoverMultiplier().setScale(2, RoundingMode.HALF_UP);
        if (turnoverMult.compareTo(BigDecimal.ZERO) < 0 || turnoverMult.compareTo(new BigDecimal("50")) > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "打码倍数须在 0 ~ 50 之间");
        }

        FirstLossBackConfigDTO beforeCfg = getConfig();
        sysConfigMutationApi.upsertValue("first_recharge_loss_back_enabled", "首充负盈利兜底是否启用",
                Boolean.TRUE.equals(req.getEnabled()) ? "1" : "0", "activity", "1-启用，0-关闭");
        sysConfigMutationApi.upsertValue("first_recharge_loss_back_rate", "首充负盈利兜底返还比例",
                rate.stripTrailingZeros().toPlainString(), "activity", "范围 0.01~0.50");
        sysConfigMutationApi.upsertValue("first_recharge_loss_back_max", "首充负盈利兜底单人封顶金额",
                maxAmt.toPlainString(), "activity", "单笔兜底体验金上限");
        sysConfigMutationApi.upsertValue("first_recharge_loss_back_min_recharge", "首充负盈利兜底最低首充金额",
                minRecharge.toPlainString(), "activity", "低于此首充金额不参与自动兜底");
        sysConfigMutationApi.upsertValue("first_recharge_loss_back_min_loss", "首充负盈利兜底最低净亏损门槛",
                minLoss.toPlainString(), "activity", "首充24h内净亏损达到此值才派发");
        sysConfigMutationApi.upsertValue("first_recharge_loss_back_turnover_multiplier", "首充负盈利兜底打码倍数",
                turnoverMult.toPlainString(), "activity", "派发体验金需完成的流水倍数");
        sysConfigMutationApi.upsertValue("first_recharge_loss_back_auto_payout_enabled", "首充负盈利兜底是否自动派发",
                Boolean.TRUE.equals(req.getAutoPayoutEnabled()) ? "1" : "0", "activity", "1-定时自动派发，0-仅手动");
        FirstLossBackConfigDTO afterCfg = getConfig();
        AuditSnapshotContext.record(
                "ACTIVITY_FIRST_LOSS",
                ACT_CODE_FIRST_LOSS_BACK,
                AuditSnapshotSanitizer.sanitizeToJson(objectMapper, beforeCfg),
                AuditSnapshotSanitizer.sanitizeToJson(objectMapper, afterCfg)
        );
        return afterCfg;
    }

    @Override
    public String targetType() {
        return "ACTIVITY_FIRST_LOSS";
    }

    @Override
    public String captureSnapshot(String targetId) {
        return AuditSnapshotSanitizer.sanitizeToJson(objectMapper, getConfig());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RollbackResult rollback(String targetId, String beforeJson) {
        String current = AuditSnapshotSanitizer.sanitizeToJson(objectMapper, getConfig());
        try {
            FirstLossBackConfigDTO target = objectMapper.readValue(beforeJson, FirstLossBackConfigDTO.class);
            FirstLossBackConfigDTO after = updateConfig(target);
            return new RollbackResult(current, AuditSnapshotSanitizer.sanitizeToJson(objectMapper, after), List.of());
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BizException(ErrorCode.BIZ_ERROR, "解析首充负盈利配置快照失败: " + ex.getMessage());
        }
    }

    @Scheduled(cron = "0 15 * * * ?")
    public void scheduledAutoPayout() {
        distributedLockHelper.tryExecuteWithLock("job:first_loss_back", 600_000L, 30_000L, () -> {
            try {
                FirstLossBackConfigDTO cfg = getConfig();
                if (!Boolean.TRUE.equals(cfg.getEnabled()) || !Boolean.TRUE.equals(cfg.getAutoPayoutEnabled())) {
                    return;
                }
                runAutoPayout(LocalDateTime.now(ZoneOffset.UTC), false);
            } catch (Exception ex) {
                log.error("首充负盈利兜底自动派发任务异常", ex);
            }
        });
    }

    /**
     * 幂等自动派发首充 24h 已结束且达标的净负盈利兜底金。
     */
    public Map<String, Object> runAutoPayout(LocalDateTime nowUtc, boolean manualTrigger) {
        FirstLossBackConfigDTO cfg = getConfig();
        Map<String, Object> summary = new LinkedHashMap<>();
        if (!Boolean.TRUE.equals(cfg.getEnabled())) {
            summary.put("scanned", 0);
            summary.put("paidCount", 0);
            summary.put("paidAmount", BigDecimal.ZERO);
            summary.put("skipped", true);
            summary.put("reason", "活动未启用");
            return summary;
        }
        if (!manualTrigger && !Boolean.TRUE.equals(cfg.getAutoPayoutEnabled())) {
            summary.put("scanned", 0);
            summary.put("paidCount", 0);
            summary.put("paidAmount", BigDecimal.ZERO);
            summary.put("skipped", true);
            summary.put("reason", "自动派发已关闭");
            return summary;
        }

        // 查询首充时间已满 24h（且在 7 天回溯窗口内）且尚未领取 FIRST_LOSS_BACK 的会员
        LocalDateTime windowEndLimit = nowUtc.minusHours(24);
        LocalDateTime lookbackStart = nowUtc.minusDays(7);

        String sql = """
                SELECT fr.user_id, fr.first_time, fr.first_amount
                FROM (
                    SELECT r.user_id,
                           COALESCE(r.audit_time, r.create_time) AS first_time,
                           r.amount AS first_amount
                    FROM finance_recharge_order r
                    WHERE r.status = 1
                      AND r.id = (
                          SELECT r2.id
                          FROM finance_recharge_order r2
                          WHERE r2.user_id = r.user_id AND r2.status = 1
                          ORDER BY COALESCE(r2.audit_time, r2.create_time) ASC, r2.id ASC
                          LIMIT 1
                      )
                ) fr
                WHERE fr.first_time >= ?
                  AND fr.first_time <= ?
                  AND NOT EXISTS (
                      SELECT 1 FROM act_reward_claim c
                      WHERE c.user_id = fr.user_id
                        AND c.act_type = 'FIRST_LOSS_BACK'
                        AND c.period_key = 'ALL'
                  )
                """;

        List<Map<String, Object>> candidates = jdbcTemplate.queryForList(
                sql, lookbackStart, windowEndLimit);

        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        int paidCount = 0;
        BigDecimal paidAmount = BigDecimal.ZERO;

        for (Map<String, Object> row : candidates) {
            Long userId = ((Number) row.get("user_id")).longValue();
            BigDecimal firstAmount = row.get("first_amount") instanceof BigDecimal bd
                    ? bd : new BigDecimal(String.valueOf(row.get("first_amount")));
            Object ftObj = row.get("first_time");
            LocalDateTime firstTime = ftObj instanceof Timestamp ts ? ts.toLocalDateTime() : (LocalDateTime) ftObj;

            if (firstAmount.compareTo(cfg.getMinRecharge()) < 0) {
                continue;
            }
            if (memberQueryApi.isBlacklisted(userId, "ACTIVITY")) {
                continue;
            }

            BigDecimal netLoss = calcNetLoss(userId, firstTime);
            if (netLoss.compareTo(cfg.getMinLoss()) < 0) {
                continue;
            }
            BigDecimal reward = calcReward(netLoss, cfg.getRate(), cfg.getMaxAmount());
            if (reward.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }

            try {
                Boolean paid = txTemplate.execute(status -> {
                    String orderNo = ActivityNoGenerator.nextNo("FLB");
                    ActRewardClaim claim = new ActRewardClaim();
                    claim.setUserId(userId);
                    claim.setActType(ACT_CODE_FIRST_LOSS_BACK);
                    claim.setPeriodKey(PERIOD_ALL);
                    claim.setGearNo(1);
                    claim.setRewardAmount(reward);
                    claim.setRewardDesc("首充24h净负盈利兜底自动派发");
                    claim.setOrderNo(orderNo);
                    claim.setCreateTime(nowUtc);
                    rewardClaimMapper.insert(claim);

                    walletMutationApi.creditBonus(
                            userId,
                            ACT_CODE_FIRST_LOSS_BACK,
                            orderNo,
                            reward,
                            cfg.getTurnoverMultiplier(),
                            "首充净负盈利兜底自动派发"
                    );
                    return true;
                });
                if (Boolean.TRUE.equals(paid)) {
                    paidCount++;
                    paidAmount = paidAmount.add(reward);
                }
            } catch (DuplicateKeyException ex) {
                log.info("首充负盈利自动派发幂等命中，跳过: userId={}", userId);
            } catch (Exception ex) {
                log.warn("首充负盈利自动派发单户失败: userId={}, err={}", userId, ex.getMessage());
            }
        }

        summary.put("scanned", candidates.size());
        summary.put("paidCount", paidCount);
        summary.put("paidAmount", paidAmount);
        summary.put("skipped", false);
        return summary;
    }

    public FirstLossBackInfoVO getInfo() {
        Long userId = SecurityUtils.getCurrentUserId();
        return computeInfo(userId);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> claim() {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.checkNotBlacklisted(userId, "ACTIVITY", "您已被限制参与活动领奖");

        FirstLossBackInfoVO info = computeInfo(userId);
        if (!Boolean.TRUE.equals(info.getEnabled())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "首充净负盈利兜底活动暂未开启");
        }
        if (Boolean.TRUE.equals(info.getClaimed())) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "您已领取过首充兜底体验金，请勿重复领取");
        }
        if (!Boolean.TRUE.equals(info.getEligible()) || info.getRewardAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, info.getClaimHint());
        }

        String orderNo = ActivityNoGenerator.nextNo("FLB");
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        ActRewardClaim claim = new ActRewardClaim();
        claim.setUserId(userId);
        claim.setActType(ACT_CODE_FIRST_LOSS_BACK);
        claim.setPeriodKey(PERIOD_ALL);
        claim.setGearNo(1);
        claim.setRewardAmount(info.getRewardAmount());
        claim.setRewardDesc("首充当日净负盈利兜底体验金");
        claim.setOrderNo(orderNo);
        claim.setCreateTime(now);
        try {
            rewardClaimMapper.insert(claim);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "您已领取过首充兜底体验金，请勿重复领取");
        }

        BigDecimal turnoverMultiplier = getNonNegativeDecimal("first_recharge_loss_back_turnover_multiplier", DEFAULT_TURNOVER_MULT);
        walletMutationApi.creditBonus(
                userId,
                ACT_CODE_FIRST_LOSS_BACK,
                orderNo,
                info.getRewardAmount(),
                turnoverMultiplier,
                "首充净负盈利兜底体验金"
        );

        var snapshot = walletQueryApi.batchGetWallets(List.of(userId)).get(userId);
        BigDecimal balance = snapshot != null && snapshot.getBalance() != null ? snapshot.getBalance() : BigDecimal.ZERO;

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("amount", info.getRewardAmount());
        result.put("balance", balance);
        result.put("orderNo", orderNo);
        return result;
    }

    private FirstLossBackInfoVO computeInfo(Long userId) {
        String enabledStr = sysConfigQueryApi.getString("first_recharge_loss_back_enabled", "1");
        boolean enabled = "1".equals(enabledStr) || "true".equalsIgnoreCase(enabledStr);
        BigDecimal rate = getPositiveDecimal("first_recharge_loss_back_rate", DEFAULT_RATE);
        BigDecimal maxAmount = getPositiveDecimal("first_recharge_loss_back_max", DEFAULT_MAX);
        BigDecimal minRecharge = getNonNegativeDecimal("first_recharge_loss_back_min_recharge", DEFAULT_MIN_RECHARGE);
        BigDecimal minLoss = getNonNegativeDecimal("first_recharge_loss_back_min_loss", DEFAULT_MIN_LOSS);

        boolean claimed = rewardClaimMapper.selectCount(
                new LambdaQueryWrapper<ActRewardClaim>()
                        .eq(ActRewardClaim::getUserId, userId)
                        .eq(ActRewardClaim::getActType, ACT_CODE_FIRST_LOSS_BACK)
                        .eq(ActRewardClaim::getPeriodKey, PERIOD_ALL)
        ) > 0;

        LocalDateTime firstRechargeTime = walletQueryApi.getFirstApprovedRechargeTime(userId);
        BigDecimal firstRechargeAmount = BigDecimal.ZERO;
        if (firstRechargeTime != null) {
            var stats = walletQueryApi.getApprovedRechargeStats(userId, firstRechargeTime, firstRechargeTime.plusSeconds(1));
            firstRechargeAmount = stats != null && stats.getFirstApprovedAmount() != null
                    ? stats.getFirstApprovedAmount() : BigDecimal.ZERO;
        }
        boolean rechargeQualified = firstRechargeTime != null && firstRechargeAmount.compareTo(minRecharge) >= 0;

        BigDecimal lossAmount = BigDecimal.ZERO;
        BigDecimal rewardAmount = BigDecimal.ZERO;
        if (firstRechargeTime != null) {
            BigDecimal netLoss = calcNetLoss(userId, firstRechargeTime);
            lossAmount = netLoss;
            if (rechargeQualified && netLoss.compareTo(minLoss) >= 0) {
                rewardAmount = calcReward(netLoss, rate, maxAmount);
            }
        }

        // 手动申领与自动派发共享 minRecharge / minLoss 资格门槛；
        // 手动申领允许首充 24h 窗口内亏损达标后即时申请（兼容 Spec 38 契约），定时自动派发在 24h 窗口结束后结算。
        boolean eligible = enabled && !claimed && rechargeQualified
                && lossAmount.compareTo(minLoss) >= 0
                && rewardAmount.compareTo(BigDecimal.ZERO) > 0;

        String claimHint;
        if (!enabled) {
            claimHint = "首充净负盈利兜底活动暂未开启";
        } else if (claimed) {
            claimHint = "您已领取过首充兜底体验金";
        } else if (firstRechargeTime == null) {
            claimHint = "完成首笔充值后，首充24小时内净亏损即可领取兜底体验金";
        } else if (!rechargeQualified) {
            claimHint = "首充金额未达门槛 " + minRecharge.stripTrailingZeros().toPlainString() + " 元，暂不可参与兜底";
        } else if (lossAmount.compareTo(minLoss) < 0) {
            claimHint = "首充24小时内净亏损未达门槛 " + minLoss.stripTrailingZeros().toPlainString() + " 元";
        } else if (rewardAmount.compareTo(BigDecimal.ZERO) <= 0) {
            claimHint = "首充24小时内暂无净亏损，继续游戏享兜底保障";
        } else {
            claimHint = "可领取 " + rewardAmount.stripTrailingZeros().toPlainString() + " 元兜底体验金";
        }

        return FirstLossBackInfoVO.builder()
                .enabled(enabled)
                .eligible(eligible)
                .claimed(claimed)
                .lossAmount(lossAmount)
                .rewardAmount(rewardAmount)
                .rate(rate)
                .maxAmount(maxAmount)
                .claimHint(claimHint)
                .build();
    }

    private BigDecimal calcNetLoss(Long userId, LocalDateTime firstRechargeTime) {
        LocalDateTime windowEnd = firstRechargeTime.plusHours(24);
        BigDecimal totalBet = safeZero(gameStatsQueryApi.getValidBetBetween(userId, firstRechargeTime, windowEnd));
        BigDecimal totalWin = safeZero(gameStatsQueryApi.getTotalWinBetween(userId, firstRechargeTime, windowEnd));
        BigDecimal netLoss = totalBet.subtract(totalWin);
        return netLoss.compareTo(BigDecimal.ZERO) > 0 ? netLoss.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
    }

    private BigDecimal calcReward(BigDecimal netLoss, BigDecimal rate, BigDecimal maxAmount) {
        if (netLoss.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal calcReward = netLoss.multiply(rate).setScale(2, RoundingMode.DOWN);
        if (calcReward.compareTo(maxAmount) > 0) {
            calcReward = maxAmount;
        }
        return calcReward.compareTo(BigDecimal.ZERO) > 0 ? calcReward : BigDecimal.ZERO;
    }

    private boolean isConfigTrue(String key, boolean defaultVal) {
        String raw = sysConfigQueryApi.getString(key, defaultVal ? "1" : "0");
        return "1".equals(raw) || "true".equalsIgnoreCase(raw);
    }

    private BigDecimal getPositiveDecimal(String key, BigDecimal defaultVal) {
        BigDecimal val = sysConfigQueryApi.getDecimal(key, defaultVal);
        return (val == null || val.compareTo(BigDecimal.ZERO) <= 0) ? defaultVal : val;
    }

    private BigDecimal getNonNegativeDecimal(String key, BigDecimal defaultVal) {
        BigDecimal val = sysConfigQueryApi.getDecimal(key, defaultVal);
        return (val == null || val.compareTo(BigDecimal.ZERO) < 0) ? defaultVal : val;
    }

    private BigDecimal safeZero(BigDecimal val) {
        return val == null ? BigDecimal.ZERO : val;
    }
}
