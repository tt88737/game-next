package com.gamenext.common.api;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 游戏投注统计只读契约（由 module-game 实现，供 module-activity 查询）。
 */
public interface GameStatsQueryApi {

    /**
     * 汇总会员历史累计有效投注额（自研彩票有效投注 + 三方游戏投注）。
     */
    BigDecimal getTotalValidBet(Long userId);

    /**
     * 批量汇总会员历史累计有效投注额。
     */
    Map<Long, BigDecimal> batchGetTotalValidBet(Collection<Long> userIds);

    /**
     * 汇总指定会员集合在时间区间 [startTime, endTime) 内的有效投注额。
     */
    BigDecimal sumValidBetByUsersBetween(Collection<Long> userIds, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * 汇总会员指定时间区间 [startTime, endTime) 内的有效投注额。
     */
    BigDecimal getValidBetBetween(Long userId, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * 汇总会员指定时间区间 [startTime, endTime) 内的总派奖金额。
     */
    BigDecimal getTotalWinBetween(Long userId, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * 查询单笔派奖金额大于等于 minAmount 的大额派奖注单明细。
     */
    List<LargePayoutDTO> listLargePayouts(BigDecimal minAmount, int limit);

    /**
     * 统计指定时间点以来的各会员下注订单数（自研彩票 + 三方游戏）。
     */
    Map<Long, Long> batchCountRecentBets(LocalDateTime since);

    /**
     * 统计指定时间区间 [startTime, endTime) 内各会员有效投注排行（按有效投注降序）。
     */
    List<UserAmountDTO> listValidBetRankingBetween(LocalDateTime startTime, LocalDateTime endTime, int limit);
}
