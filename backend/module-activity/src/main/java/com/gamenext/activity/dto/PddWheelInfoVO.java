package com.gamenext.activity.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class PddWheelInfoVO {
    private Integer roundNo;
    private BigDecimal targetAmount;
    private BigDecimal currentAmount;
    private Integer spinsLeft;
    /**
     * 0进行中 / 1可领 / 2已领
     */
    private Integer status;
    private BigDecimal recentPrize;
    private BigDecimal spinAmount;
}
