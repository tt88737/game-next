package com.gamenext.activity.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ActReliefConfigVO {
    private Long id;
    private BigDecimal minLossAmount;
    private BigDecimal rewardAmount;
    private Integer sortOrder;
    private Integer status;
}
