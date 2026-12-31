package com.gamenext.member.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResponsibleGamingVO {

    private Boolean enabled;
    private BigDecimal dailyDepositLimit;
    private BigDecimal weeklyDepositLimit;
    private BigDecimal monthlyDepositLimit;
    private BigDecimal dailyLossLimit;
    private LocalDateTime coolingOffUntil;
    private LocalDateTime selfExcludedUntil;
    private Boolean restricted;
    private Map<String, PendingLimitItem> pendingLimits;
    private LocalDateTime updateTime;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PendingLimitItem {
        private BigDecimal value;
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "UTC")
        private LocalDateTime effectiveAt;
    }
}
