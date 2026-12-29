package com.gamenext.report.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class LoginActiveReportVO {

    private List<DailyLoginActiveItem> dailyStats;
    private List<SamePhoneAlertItem> samePhoneAlerts;

    @Data
    public static class DailyLoginActiveItem {
        private String statDate;
        private long dau;
        private long loginCount;
        private long failCount;
        private BigDecimal avgLoginFreq;
    }

    @Data
    public static class SamePhoneAlertItem {
        private String phone;
        private int accountCount;
        private List<Long> userIds;
        private List<String> accounts;
    }
}
