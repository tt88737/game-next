package com.gamenext.report.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class LtvLifecycleReportItemVO {

    private String regDate;
    private String channelCode;
    private long registerCount;
    private long payingUsers;
    private BigDecimal totalRecharge;
    private BigDecimal totalWithdraw;
    private BigDecimal netContribution;
    private BigDecimal arpu;
    private BigDecimal arppu;
    private BigDecimal payRate;
}
