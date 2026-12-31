package com.gamenext.common.api;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 会员查询契约（由 module-member 实现，供 module-finance 跨模块调用）。
 */
public interface MemberQueryApi {

    /**
     * 校验会员是否存在且状态正常，返回基础信息。
     */
    MemberBriefDTO getRequiredActiveMember(Long userId);

    /**
     * 批量查询会员基础信息，避免 N+1。
     */
    Map<Long, MemberBriefDTO> batchGetMembers(Collection<Long> userIds);

    /**
     * 校验银行卡归属于指定会员并返回快照。
     */
    BankCardSnapshotDTO getOwnedBankCard(Long userId, Long bankCardId);

    /**
     * 判断会员是否已绑定至少一张提现账户。
     */
    boolean hasBankCard(Long userId);

    /**
     * 查询会员注册时间（UTC）。
     */
    LocalDateTime getMemberCreateTime(Long userId);

    /**
     * 按会员账号模糊检索会员 ID 列表。
     */
    List<Long> findUserIdsByAccountLike(String accountLike);

    /**
     * 按会员账号精确查询会员基础信息（不存在返回 null）。
     */
    default MemberBriefDTO findByAccount(String account) {
        return null;
    }

    /**
     * 统计会员直属有效下级人数（status = 1）。
     */
    long countDirectSubordinates(Long userId);

    /**
     * 查询会员直属有效下级 ID 列表（status = 1）。
     */
    List<Long> listDirectSubordinateIds(Long userId);

    /**
     * 判断会员是否处于生效中的风控黑名单（blockType: BETTING / ACTIVITY）。
     */
    boolean isBlacklisted(Long userId, String blockType);

    /**
     * 校验会员未被加入指定类型风控黑名单，否则抛出 FORBIDDEN 业务异常。
     */
    default void checkNotBlacklisted(Long userId, String blockType, String message) {
        if (isBlacklisted(userId, blockType)) {
            throw new com.gamenext.common.exception.BizException(
                    com.gamenext.common.exception.ErrorCode.FORBIDDEN, message);
        }
    }

    /**
     * 负责任博彩充值前校验（冷静期/自我排除抛 40300，超充值限额抛 40001）。
     */
    default void checkDepositAllowed(Long userId, BigDecimal amount) {
    }

    /**
     * 负责任博彩投注/进入真钱游戏前校验（冷静期/自我排除抛 40300，超当日净亏损限额抛 40001）。
     */
    default void checkBetAllowed(Long userId) {
    }

    /**
     * 提现 KYC 强校验（开启 compliance_require_kyc_for_withdraw 且非 APPROVED 时抛 40001）。
     */
    default void checkWithdrawKycAllowed(Long userId) {
    }
}
