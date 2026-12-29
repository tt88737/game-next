package com.gamenext.member.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class AgentGiftCodeCreateReq {

    @NotNull(message = "总金额不能为空")
    @DecimalMin(value = "0.01", message = "总金额必须大于0")
    private BigDecimal totalAmount;

    @NotNull(message = "最大领取人数不能为空")
    @Min(value = 1, message = "最大领取人数至少为1")
    private Integer maxCount;
}
