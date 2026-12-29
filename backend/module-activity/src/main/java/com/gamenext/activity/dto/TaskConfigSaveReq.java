package com.gamenext.activity.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class TaskConfigSaveReq {

    private Long id;

    @NotBlank(message = "任务编码不能为空")
    private String taskCode;

    @NotBlank(message = "任务类型不能为空")
    private String taskType;

    @NotBlank(message = "任务标题不能为空")
    private String title;

    @NotNull(message = "目标打码量不能为空")
    @DecimalMin(value = "0.01", message = "目标打码量必须大于 0")
    private BigDecimal targetBet;

    @NotNull(message = "奖励金额不能为空")
    @DecimalMin(value = "0.01", message = "奖励金额必须大于 0")
    private BigDecimal rewardAmount;

    @DecimalMin(value = "0.00", message = "奖励打码倍数不能小于 0")
    private BigDecimal turnoverMultiplier;

    @DecimalMin(value = "0.00", message = "单日预算上限不能小于 0")
    private BigDecimal dailyBudgetLimit;

    private Integer sortOrder;

    private Integer status;
}
