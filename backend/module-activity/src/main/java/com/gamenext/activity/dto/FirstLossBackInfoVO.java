package com.gamenext.activity.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FirstLossBackInfoVO {

    private Boolean enabled;
    private Boolean eligible;
    private Boolean claimed;
    private BigDecimal lossAmount;
    private BigDecimal rewardAmount;
    private BigDecimal rate;
    private BigDecimal maxAmount;
    private String claimHint;
}
