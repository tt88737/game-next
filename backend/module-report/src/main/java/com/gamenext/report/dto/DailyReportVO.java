package com.gamenext.report.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class DailyReportVO {

    private String statDate;
    private long registerCount;
    private BigDecimal rechargeAmount;
    private BigDecimal withdrawAmount;
    private BigDecimal validBet;
    private BigDecimal winAmount;
    private BigDecimal netProfit;
}
