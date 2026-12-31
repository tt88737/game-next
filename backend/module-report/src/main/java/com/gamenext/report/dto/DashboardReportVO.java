package com.gamenext.report.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class DashboardReportVO {

    private long todayRegisterCount;
    private BigDecimal todayRechargeAmount;
    private BigDecimal todayWithdrawAmount;
    private BigDecimal todayValidBet;
    private BigDecimal todayWinAmount;
    private BigDecimal todayNetProfit;

    private long totalRegisterCount;
    private BigDecimal totalRechargeAmount;
    private BigDecimal totalWithdrawAmount;
    private BigDecimal totalValidBet;
    private BigDecimal totalWinAmount;
    private BigDecimal totalNetProfit;

    private Long pendingRechargeCount;
    private Long pendingWithdrawCount;
    private Long pendingReplenishCount;
    private Long pendingWorkOrderCount;
    private Long circuitOpenChannelCount;
}
