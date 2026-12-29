package com.gamenext.activity.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class H5ReliefInfoVO {
    private BigDecimal yesterdayLoss;
    private boolean eligible;
    private boolean claimed;
    private BigDecimal rewardAmount;
    private List<ActReliefConfigVO> tiers;
}
