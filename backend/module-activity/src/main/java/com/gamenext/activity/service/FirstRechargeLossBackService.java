package com.gamenext.activity.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.activity.dto.FirstLossBackInfoVO;
import com.gamenext.activity.entity.ActRewardClaim;
import com.gamenext.activity.mapper.ActRewardClaimMapper;
import com.gamenext.common.api.GameStatsQueryApi;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.api.WalletQueryApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class FirstRechargeLossBackService {

    public static final String ACT_CODE_FIRST_LOSS_BACK = "FIRST_LOSS_BACK";
    private static final String PERIOD_ALL = "ALL";
    private static final BigDecimal DEFAULT_RATE = new BigDecimal("0.10");
    private static final BigDecimal DEFAULT_MAX = new BigDecimal("188.00");

    private final ActRewardClaimMapper rewardClaimMapper;
    private final WalletQueryApi walletQueryApi;
    private final WalletMutationApi walletMutationApi;
    private final GameStatsQueryApi gameStatsQueryApi;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final MemberQueryApi memberQueryApi;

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

        walletMutationApi.creditBonus(
                userId,
                ACT_CODE_FIRST_LOSS_BACK,
                orderNo,
                info.getRewardAmount(),
                BigDecimal.ONE,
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

        boolean claimed = rewardClaimMapper.selectCount(
                new LambdaQueryWrapper<ActRewardClaim>()
                        .eq(ActRewardClaim::getUserId, userId)
                        .eq(ActRewardClaim::getActType, ACT_CODE_FIRST_LOSS_BACK)
                        .eq(ActRewardClaim::getPeriodKey, PERIOD_ALL)
        ) > 0;

        LocalDateTime firstRechargeTime = walletQueryApi.getFirstApprovedRechargeTime(userId);
        BigDecimal lossAmount = BigDecimal.ZERO;
        BigDecimal rewardAmount = BigDecimal.ZERO;

        if (firstRechargeTime != null) {
            LocalDateTime windowEnd = firstRechargeTime.plusHours(24);
            BigDecimal totalBet = safeZero(gameStatsQueryApi.getValidBetBetween(userId, firstRechargeTime, windowEnd));
            BigDecimal totalWin = safeZero(gameStatsQueryApi.getTotalWinBetween(userId, firstRechargeTime, windowEnd));
            BigDecimal netLoss = totalBet.subtract(totalWin);
            if (netLoss.compareTo(BigDecimal.ZERO) > 0) {
                lossAmount = netLoss.setScale(2, RoundingMode.HALF_UP);
                BigDecimal calcReward = netLoss.multiply(rate).setScale(2, RoundingMode.DOWN);
                if (calcReward.compareTo(maxAmount) > 0) {
                    calcReward = maxAmount;
                }
                if (calcReward.compareTo(BigDecimal.ZERO) > 0) {
                    rewardAmount = calcReward;
                }
            }
        }

        boolean eligible = enabled && !claimed && firstRechargeTime != null
                && rewardAmount.compareTo(BigDecimal.ZERO) > 0;

        String claimHint;
        if (!enabled) {
            claimHint = "首充净负盈利兜底活动暂未开启";
        } else if (claimed) {
            claimHint = "您已领取过首充兜底体验金";
        } else if (firstRechargeTime == null) {
            claimHint = "完成首笔充值后，首充24小时内净亏损即可领取兜底体验金";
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

    private BigDecimal getPositiveDecimal(String key, BigDecimal defaultVal) {
        BigDecimal val = sysConfigQueryApi.getDecimal(key, defaultVal);
        return (val == null || val.compareTo(BigDecimal.ZERO) <= 0) ? defaultVal : val;
    }

    private BigDecimal safeZero(BigDecimal val) {
        return val == null ? BigDecimal.ZERO : val;
    }
}
