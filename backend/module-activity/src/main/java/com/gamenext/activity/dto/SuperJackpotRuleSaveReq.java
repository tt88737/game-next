package com.gamenext.activity.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class SuperJackpotRuleSaveReq {

    private Long id;

    @NotBlank(message = "规则名称不能为空")
    private String ruleName;

    private String gameCode;

    @NotNull(message = "最低投注额不能为空")
    @DecimalMin(value = "0.0001", message = "最低投注额必须大于 0")
    private BigDecimal minBetAmount;

    @NotNull(message = "最低中奖倍数不能为空")
    @DecimalMin(value = "1.00", message = "最低中奖倍数不能小于 1")
    private BigDecimal minMultiplier;

    @NotNull(message = "奖励金额不能为空")
    @DecimalMin(value = "0.0001", message = "奖励金额必须大于 0")
    private BigDecimal bonusAmount;

    private Integer sortOrder;
    private Integer status;
}
