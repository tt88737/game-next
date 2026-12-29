package com.gamenext.common.event;

import java.math.BigDecimal;

/**
 * 游戏中奖派奖领域事件（在彩票或三方游戏中奖结算后发布，供超级大奖等活动引擎异步监听）。
 */
public record GameWinSettledEvent(
        String orderNo,
        Long userId,
        String gameCode,
        BigDecimal betAmount,
        BigDecimal winAmount
) {
}
