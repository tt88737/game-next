package com.gamenext.common.event;

import java.math.BigDecimal;

/**
 * 充值审核通过领域事件（在充值订单审核入账后发布，供 VIP 经验成长消费）。
 */
public record RechargeApprovedEvent(
        String orderNo,
        Long userId,
        BigDecimal amount
) {
}
