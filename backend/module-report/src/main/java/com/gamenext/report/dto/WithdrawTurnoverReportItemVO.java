package com.gamenext.report.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class WithdrawTurnoverReportItemVO {

    private String statDate;
    private long totalCount;
    private long approvedCount;
    private long rejectedCount;
    private long pendingCount;
    private BigDecimal passRate;
    private BigDecimal withdrawAmount;
    private BigDecimal appliedAmount;
    private BigDecimal validBetTurnover;
    private BigDecimal turnoverToWithdrawRatio;
}
