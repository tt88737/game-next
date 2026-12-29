package com.gamenext.activity.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ReliefConfigSaveReq {

    private Long id;

    @NotNull(message = "最低亏损门槛不能为空")
    @DecimalMin(value = "0.01", message = "最低亏损门槛必须大于 0")
    private BigDecimal minLossAmount;

    @NotNull(message = "救济金金额不能为空")
    @DecimalMin(value = "0.01", message = "救济金金额必须大于 0")
    private BigDecimal rewardAmount;

    private Integer sortOrder;

    private Integer status;
}
