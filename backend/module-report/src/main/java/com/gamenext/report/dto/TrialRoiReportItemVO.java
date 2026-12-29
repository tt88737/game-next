package com.gamenext.report.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class TrialRoiReportItemVO {

    private String channelCode;
    private String channelName;
    private BigDecimal adCost;
    private long trialUsers;
    private long registerCount;
    private long firstDepositUsers;
    private BigDecimal totalRecharge;
    private BigDecimal totalWithdraw;
    private BigDecimal netRevenue;
    private BigDecimal trialToRegRate;
    private BigDecimal regToDepositRate;
    private BigDecimal roi;
}
