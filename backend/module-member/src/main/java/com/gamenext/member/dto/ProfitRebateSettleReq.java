package com.gamenext.member.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ProfitRebateSettleReq {

    @NotBlank(message = "结算周期不能为空（格式 yyyy-MM）")
    private String periodKey;

    @NotNull(message = "返佣分成比例不能为空")
    @DecimalMin(value = "0.0001", message = "返佣分成比例必须大于 0")
    @DecimalMax(value = "1.0000", message = "返佣分成比例不能超过 1")
    private BigDecimal rebateRate;

    private Boolean dryRun = Boolean.FALSE;
}
