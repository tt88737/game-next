package com.gamenext.finance.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BatchGrantDiscountResp {

    private String batchNo;
    private int successCount;
    private int failCount;
    private List<FailureItem> failures;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FailureItem {
        private int index;
        private Long userId;
        private String username;
        private BigDecimal amount;
        private String reason;
    }
}
