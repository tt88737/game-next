package com.gamenext.common.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 会员已审核充值统计 DTO。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RechargeStatsDTO {

    /**
     * 指定时间窗口（当日）已审核入账充值总额。
     */
    private BigDecimal todayApprovedAmount;

    /**
     * 历史首笔已审核入账充值金额（无记录时为 0）。
     */
    private BigDecimal firstApprovedAmount;
}
