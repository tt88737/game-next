package com.gamenext.finance.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class AutoWithdrawConfigReq {

    @NotNull(message = "自动出款开关不能为空")
    private Boolean enabled;

    @NotNull(message = "自动出款单笔上限不能为空")
    @DecimalMin(value = "0.00", message = "自动出款单笔上限不能小于 0")
    private BigDecimal maxAmount;
}
