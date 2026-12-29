package com.gamenext.finance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class TurnoverAdjustReq {

    @NotNull(message = "会员ID不能为空")
    private Long userId;

    @NotBlank(message = "调整模式不能为空")
    private String mode;

    private BigDecimal amount;

    private String remark;
}
