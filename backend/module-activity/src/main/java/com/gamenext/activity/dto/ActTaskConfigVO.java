package com.gamenext.activity.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ActTaskConfigVO {
    private Long id;
    private String taskCode;
    private String taskType;
    private String title;
    private BigDecimal targetBet;
    private BigDecimal rewardAmount;
    private BigDecimal turnoverMultiplier;
    private BigDecimal dailyBudgetLimit;
    private Integer sortOrder;
    private Integer status;
}
