package com.gamenext.report.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class RewardOverviewReportItemVO {

    private String statDate;
    private BigDecimal activityAmount;
    private BigDecimal activityRatio;
    private BigDecimal vipAmount;
    private BigDecimal vipRatio;
    private BigDecimal washAmount;
    private BigDecimal washRatio;
    private BigDecimal rebateAmount;
    private BigDecimal rebateRatio;
    private BigDecimal discountAmount;
    private BigDecimal discountRatio;
    private BigDecimal totalAmount;
}
