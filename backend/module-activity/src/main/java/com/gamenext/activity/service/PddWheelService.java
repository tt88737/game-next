package com.gamenext.activity.service;

import com.gamenext.activity.dto.PddWheelInfoVO;
import com.gamenext.activity.entity.ActPddWheelProgress;
import com.gamenext.activity.mapper.ActPddWheelProgressMapper;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.WalletMutationApi;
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
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Service
@RequiredArgsConstructor
public class PddWheelService {

    private static final BigDecimal DEFAULT_TARGET_AMOUNT = new BigDecimal("100.00");
    private static final BigDecimal[] SPIN_POOL = {
            new BigDecimal("18.88"),
            new BigDecimal("25.00"),
            new BigDecimal("28.88"),
            new BigDecimal("35.00"),
            new BigDecimal("42.00")
    };

    private final ActPddWheelProgressMapper progressMapper;
    private final MemberQueryApi memberQueryApi;
    private final WalletMutationApi walletMutationApi;

    @Transactional(rollbackFor = Exception.class)
    public PddWheelInfoVO getInfo() {
        Long userId = SecurityUtils.getCurrentUserId();
        ActPddWheelProgress progress = getOrInitActiveProgress(userId);
        return toVO(progress, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public PddWheelInfoVO spin() {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.checkNotBlacklisted(userId, "ACTIVITY", "您已被限制参与活动领奖");
        ActPddWheelProgress progress = getOrInitActiveProgress(userId);

        if (progress.getStatus() != null && progress.getStatus() == 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "本轮进度已满，请先一键领取奖励");
        }
        if (progress.getSpinsLeft() == null || progress.getSpinsLeft() <= 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "暂无抽奖次数，邀请有效好友可获得更多次数");
        }

        BigDecimal remainingToTarget = progress.getTargetAmount().subtract(progress.getCurrentAmount());
        if (remainingToTarget.compareTo(BigDecimal.ZERO) <= 0) {
            progress.setStatus(1);
            progress.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
            progressMapper.updateById(progress);
            throw new BizException(ErrorCode.BIZ_ERROR, "本轮进度已满，请先一键领取奖励");
        }

        BigDecimal rawSpin = SPIN_POOL[ThreadLocalRandom.current().nextInt(SPIN_POOL.length)];
        // 护栏：单轮金额上限不超过 targetAmount
        BigDecimal actualSpin = rawSpin.min(remainingToTarget).setScale(2, RoundingMode.DOWN);
        if (actualSpin.compareTo(BigDecimal.ZERO) <= 0) {
            actualSpin = remainingToTarget;
        }

        BigDecimal newCurrent = progress.getCurrentAmount().add(actualSpin);
        if (newCurrent.compareTo(progress.getTargetAmount()) >= 0) {
            newCurrent = progress.getTargetAmount();
            progress.setStatus(1);
        }

        progress.setCurrentAmount(newCurrent);
        progress.setSpinsLeft(progress.getSpinsLeft() - 1);
        progress.setRecentPrize(actualSpin);
        progress.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        progressMapper.updateById(progress);

        return toVO(progress, actualSpin);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> claim() {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.checkNotBlacklisted(userId, "ACTIVITY", "您已被限制参与活动领奖");
        ActPddWheelProgress progress = getOrInitActiveProgress(userId);

        if (progress.getStatus() == null || progress.getStatus() != 1
                || progress.getCurrentAmount().compareTo(progress.getTargetAmount()) < 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "当前进度未满，暂不可领取");
        }

        String orderNo = ActivityNoGenerator.nextNo("PDD");
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        progress.setStatus(2);
        progress.setOrderNo(orderNo);
        progress.setUpdateTime(now);
        progressMapper.updateById(progress);

        BigDecimal rewardAmount = progress.getTargetAmount();
        walletMutationApi.creditBonus(
                userId,
                "ACT_PDD_WHEEL",
                orderNo,
                rewardAmount,
                BigDecimal.ONE,
                "邀请裂变转盘第" + progress.getRoundNo() + "轮奖励"
        );

        // 自动开启下一轮，继承剩余抽奖次数与下级人数快照
        ActPddWheelProgress nextRound = new ActPddWheelProgress();
        nextRound.setUserId(userId);
        nextRound.setRoundNo(progress.getRoundNo() + 1);
        nextRound.setTargetAmount(DEFAULT_TARGET_AMOUNT);
        nextRound.setCurrentAmount(BigDecimal.ZERO);
        nextRound.setSpinsLeft(progress.getSpinsLeft() == null ? 0 : progress.getSpinsLeft());
        nextRound.setLastSubCount(progress.getLastSubCount() == null ? 0 : progress.getLastSubCount());
        nextRound.setStatus(0);
        nextRound.setRecentPrize(BigDecimal.ZERO);
        nextRound.setCreateTime(now);
        nextRound.setUpdateTime(now);
        progressMapper.insert(nextRound);

        return Map.of(
                "roundNo", progress.getRoundNo(),
                "rewardAmount", rewardAmount,
                "orderNo", orderNo,
                "nextRoundNo", nextRound.getRoundNo()
        );
    }

    private ActPddWheelProgress getOrInitActiveProgress(Long userId) {
        int subCount = (int) memberQueryApi.countDirectSubordinates(userId);
        ActPddWheelProgress progress = progressMapper.selectLatestForUpdate(userId);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        if (progress == null) {
            ActPddWheelProgress init = new ActPddWheelProgress();
            init.setUserId(userId);
            init.setRoundNo(1);
            init.setTargetAmount(DEFAULT_TARGET_AMOUNT);
            init.setCurrentAmount(BigDecimal.ZERO);
            // 新用户赠送初始 1 次免费机会 + 当前有效下级数
            init.setSpinsLeft(1 + subCount);
            init.setLastSubCount(subCount);
            init.setStatus(0);
            init.setRecentPrize(BigDecimal.ZERO);
            init.setCreateTime(now);
            init.setUpdateTime(now);
            try {
                progressMapper.insert(init);
                return init;
            } catch (DuplicateKeyException ex) {
                progress = progressMapper.selectLatestForUpdate(userId);
            }
        }

        if (progress.getStatus() != null && progress.getStatus() == 2) {
            ActPddWheelProgress next = new ActPddWheelProgress();
            next.setUserId(userId);
            next.setRoundNo(progress.getRoundNo() + 1);
            next.setTargetAmount(DEFAULT_TARGET_AMOUNT);
            next.setCurrentAmount(BigDecimal.ZERO);
            int delta = Math.max(0, subCount - (progress.getLastSubCount() == null ? 0 : progress.getLastSubCount()));
            next.setSpinsLeft((progress.getSpinsLeft() == null ? 0 : progress.getSpinsLeft()) + delta);
            next.setLastSubCount(subCount);
            next.setStatus(0);
            next.setRecentPrize(BigDecimal.ZERO);
            next.setCreateTime(now);
            next.setUpdateTime(now);
            progressMapper.insert(next);
            return next;
        }

        int lastSub = progress.getLastSubCount() == null ? 0 : progress.getLastSubCount();
        if (subCount > lastSub) {
            progress.setSpinsLeft((progress.getSpinsLeft() == null ? 0 : progress.getSpinsLeft()) + (subCount - lastSub));
            progress.setLastSubCount(subCount);
            progress.setUpdateTime(now);
            progressMapper.updateById(progress);
        }
        return progress;
    }

    private PddWheelInfoVO toVO(ActPddWheelProgress p, BigDecimal spinAmount) {
        PddWheelInfoVO vo = new PddWheelInfoVO();
        vo.setRoundNo(p.getRoundNo());
        vo.setTargetAmount(p.getTargetAmount());
        vo.setCurrentAmount(p.getCurrentAmount());
        vo.setSpinsLeft(p.getSpinsLeft());
        vo.setStatus(p.getStatus());
        vo.setRecentPrize(p.getRecentPrize());
        vo.setSpinAmount(spinAmount);
        return vo;
    }
}
