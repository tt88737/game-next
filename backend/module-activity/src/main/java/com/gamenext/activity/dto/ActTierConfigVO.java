package com.gamenext.activity.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ActTierConfigVO {
    private Long id;
    private String actCode;
    private Integer tierNo;
    private String tierName;
    private BigDecimal thresholdAmount;
    private BigDecimal rewardAmount;
    private Integer status;
    private LocalDateTime updateTime;
}
