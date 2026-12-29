package com.gamenext.system.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class PromotionEffectVO {

    private String channelCode;

    private String channelName;

    private BigDecimal adCost;

    private Long downloadCount;

    private Long registerCount;

    private Long firstRechargeUsers;

    private BigDecimal firstRechargeAmount;

    private Long repeatRechargeUsers;

    private BigDecimal repeatRechargeAmount;

    private BigDecimal totalRechargeAmount;

    private BigDecimal withdrawTotal;

    private BigDecimal netProfit;

    private BigDecimal roiPercent;
}
