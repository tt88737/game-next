package com.gamenext.report.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class AdvancedReportVO {

    private DepositTiers depositTiers;
    private List<SafeDailyItem> safeDaily;
    private RetentionSummary retentionSummary;

    @Data
    public static class DepositTiers {
        private long firstDepositUsers;
        private BigDecimal firstDepositAmount;
        private long secondDepositUsers;
        private BigDecimal secondDepositAmount;
        private long thirdPlusDepositUsers;
        private BigDecimal thirdPlusDepositAmount;
    }

    @Data
    public static class SafeDailyItem {
        private String statDate;
        private BigDecimal depositAmount;
        private BigDecimal withdrawAmount;
        private BigDecimal interestPaid;
    }

    @Data
    public static class RetentionSummary {
        private long totalMembers;
        private long activeToday;
        private long active7d;
        private long rechargedMembers;
    }
}
