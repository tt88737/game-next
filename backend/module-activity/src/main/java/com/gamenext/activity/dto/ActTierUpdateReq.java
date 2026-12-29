package com.gamenext.activity.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ActTierUpdateReq {
    private Long id;
    private String actCode;
    private Integer tierNo;

    @NotBlank(message = "档位名称不能为空")
    private String tierName;

    @NotNull(message = "门槛金额不能为空")
    @DecimalMin(value = "0", message = "门槛金额不能为负数")
    private BigDecimal thresholdAmount;

    @NotNull(message = "奖励金额不能为空")
    @DecimalMin(value = "0", message = "奖励金额不能为负数")
    private BigDecimal rewardAmount;

    @NotNull(message = "状态不能为空")
    @Min(value = 0, message = "状态仅支持 0 或 1")
    @Max(value = 1, message = "状态仅支持 0 或 1")
    private Integer status;

    private LocalDateTime updateTime;
}
