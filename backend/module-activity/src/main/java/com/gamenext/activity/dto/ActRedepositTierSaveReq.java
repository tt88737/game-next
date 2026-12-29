package com.gamenext.activity.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ActRedepositTierSaveReq {

    private Long id;

    @NotBlank(message = "周期类型不能为空")
    private String periodType;

    @NotNull(message = "最低充值门槛不能为空")
    @DecimalMin(value = "0.01", message = "最低充值门槛必须大于 0")
    private BigDecimal minRechargeAmount;

    @NotNull(message = "奖励金额不能为空")
    @DecimalMin(value = "0.01", message = "奖励金额必须大于 0")
    private BigDecimal rewardAmount;

    private Integer status;
}
