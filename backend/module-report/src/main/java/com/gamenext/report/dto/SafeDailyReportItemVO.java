package com.gamenext.report.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class SafeDailyReportItemVO {

    private String statDate;
    private BigDecimal depositAmount;
    private BigDecimal withdrawAmount;
    private BigDecimal netFlow;
    private BigDecimal interestPaid;
    private long depositCount;
    private long withdrawCount;
    private long interestUsers;
}
