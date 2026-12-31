package com.gamenext.member.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ResponsibleGamingUpdateReq {

    private BigDecimal dailyDepositLimit;
    private BigDecimal weeklyDepositLimit;
    private BigDecimal monthlyDepositLimit;
    private BigDecimal dailyLossLimit;
    private Integer coolingOffHours;   // 24 / 72 / 168 / 720
    private Integer selfExcludeDays;   // 30 / 90 / 180 / 365
}
