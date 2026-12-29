package com.gamenext.activity.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class H5TaskItemVO {
    private Long id;
    private String taskCode;
    private String taskType;
    private String title;
    private BigDecimal targetBet;
    private BigDecimal currentBet;
    private BigDecimal rewardAmount;
    private boolean claimed;
}
