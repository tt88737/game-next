package com.gamenext.activity.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.activity.dto.SuperJackpotVO;
import com.gamenext.activity.entity.ActSuperJackpot;
import com.gamenext.activity.mapper.ActSuperJackpotMapper;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class SuperJackpotService {

    private final ActSuperJackpotMapper superJackpotMapper;
    private final MemberQueryApi memberQueryApi;
    private final WalletMutationApi walletMutationApi;

    public List<SuperJackpotVO> listMyJackpots() {
        Long userId = SecurityUtils.getCurrentUserId();
        return superJackpotMapper.selectList(
                new LambdaQueryWrapper<ActSuperJackpot>()
                        .eq(ActSuperJackpot::getUserId, userId)
                        .orderByDesc(ActSuperJackpot::getId)
        ).stream().map(this::toVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> claimJackpot(Long id) {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.checkNotBlacklisted(userId, "ACTIVITY", "您已被限制参与活动领奖");

        ActSuperJackpot jackpot = superJackpotMapper.selectById(id);
        if (jackpot == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "超级大奖记录不存在");
        }
        if (!userId.equals(jackpot.getUserId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权领取他人的超级大奖");
        }
        if (!"CLAIMABLE".equals(jackpot.getStatus())) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "该超级大奖已领取或不可领取");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        int updated = superJackpotMapper.claimIfClaimable(id, userId, now);
        if (updated != 1) {
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "该超级大奖已领取，请勿重复操作");
        }

        String orderNo = "SJ" + id;
        walletMutationApi.creditBonus(
                userId,
                "SUPER_JACKPOT",
                orderNo,
                jackpot.getBonusAmount(),
                BigDecimal.ONE,
                "超级大奖领奖：" + jackpot.getGameCode()
        );
        return Map.of(
                "id", id,
                "bonusAmount", jackpot.getBonusAmount(),
                "status", "CLAIMED",
                "claimedAt", now
        );
    }

    private SuperJackpotVO toVO(ActSuperJackpot e) {
        SuperJackpotVO vo = new SuperJackpotVO();
        vo.setId(e.getId());
        vo.setGameCode(e.getGameCode());
        vo.setBetAmount(e.getBetAmount());
        vo.setWinMultiplier(e.getWinMultiplier());
        vo.setBonusAmount(e.getBonusAmount());
        vo.setStatus(e.getStatus());
        vo.setCreatedAt(e.getCreatedAt());
        vo.setClaimedAt(e.getClaimedAt());
        return vo;
    }
}
