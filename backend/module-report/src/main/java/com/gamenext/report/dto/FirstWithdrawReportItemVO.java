package com.gamenext.report.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class FirstWithdrawReportItemVO {

    private String statDate;
    private long firstWithdrawUsers;
    private BigDecimal firstWithdrawAmount;
    private long totalWithdrawUsers;
    private BigDecimal totalWithdrawAmount;
    private BigDecimal firstWithdrawUserRatio;
    private BigDecimal firstWithdrawAmountRatio;
}
