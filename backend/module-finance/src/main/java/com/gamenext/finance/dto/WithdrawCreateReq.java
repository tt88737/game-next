package com.gamenext.finance.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class WithdrawCreateReq {

    @NotNull(message = "银行卡 ID 不能为空")
    private Long bankCardId;

    @NotNull(message = "提现金额不能为空")
    @DecimalMin(value = "0.01", message = "提现金额最小为 0.01")
    private BigDecimal amount;

    private String remark;
}
