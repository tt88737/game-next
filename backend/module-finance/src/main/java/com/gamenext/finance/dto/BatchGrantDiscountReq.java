package com.gamenext.finance.dto;

import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class BatchGrantDiscountReq {

    private String discountType;
    private BigDecimal turnoverMultiplier;
    private String remark;

    @NotEmpty(message = "发放明细列表不能为空")
    private List<Item> items;

    @Data
    public static class Item {
        private Long userId;
        private String username;
        private BigDecimal amount;
    }
}
