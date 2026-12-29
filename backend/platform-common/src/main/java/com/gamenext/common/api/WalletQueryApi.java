package com.gamenext.common.api;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Map;

/**
 * 钱包只读查询契约（由 module-finance 实现，供跨模块查询）。
 */
public interface WalletQueryApi {

    /**
     * 批量查询会员钱包快照；入参为空时直接返回空 Map。
     */
    Map<Long, WalletSnapshotDTO> batchGetWallets(Collection<Long> userIds);

    /**
     * 查询会员在指定时间窗口内的当日已审充值总额及历史首笔已审充值金额。
     */
    RechargeStatsDTO getApprovedRechargeStats(Long userId, LocalDateTime dayStart, LocalDateTime dayEnd);

    /**
     * 查询会员历史首笔已审核入账充值时间（无记录时返回 null）。
     */
    LocalDateTime getFirstApprovedRechargeTime(Long userId);

    /**
     * 批量查询会员历史累计已审充值总额。
     */
    Map<Long, BigDecimal> batchSumApprovedRecharge(Collection<Long> userIds);

    /**
     * 汇总指定会员集合在时间区间 [startTime, endTime] 内的已审充值总额。
     */
    BigDecimal sumApprovedRechargeByUsersBetween(Collection<Long> userIds, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * 统计指定时间点以来各会员的奖励/返佣/活动派奖总额。
     */
    Map<Long, BigDecimal> batchSumBonusSince(LocalDateTime since);
}
