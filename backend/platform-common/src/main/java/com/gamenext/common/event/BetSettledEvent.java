package com.gamenext.common.event;

import java.math.BigDecimal;

/**
 * 注单结算领域事件（在彩票或三方游戏结算落库后发布，供成长与返佣引擎异步事务监听消费）。
 */
public record BetSettledEvent(
        String orderNo,
        Long userId,
        String gameKind,
        BigDecimal validBetAmount
) {
}
