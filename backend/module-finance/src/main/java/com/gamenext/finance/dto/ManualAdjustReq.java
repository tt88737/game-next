package com.gamenext.finance.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ManualAdjustReq {

    @NotNull(message = "会员 ID 不能为空")
    private Long userId;

    /**
     * 调整类型：ADD 加款 / SUB 减款
     */
    @NotBlank(message = "调整类型不能为空")
    private String adjustType;

    @NotNull(message = "金额不能为空")
    @DecimalMin(value = "0.01", message = "调整金额最小为 0.01")
    private BigDecimal amount;

    @NotBlank(message = "备注不能为空")
    private String remark;
}
