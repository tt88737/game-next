package com.gamenext.finance.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class RechargeCreateReq {

    @NotNull(message = "充值金额不能为空")
    @DecimalMin(value = "0.01", message = "充值金额最小为 0.01")
    private BigDecimal amount;

    private String channelCode;

    private String channelName;

    private String remark;
}
