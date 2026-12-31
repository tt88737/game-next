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
public class FirstLossBackConfigDTO {

    private Boolean enabled;
    private BigDecimal rate;
    private BigDecimal maxAmount;
    private BigDecimal minRecharge;
    private BigDecimal minLoss;
    private BigDecimal turnoverMultiplier;
    private Boolean autoPayoutEnabled;
}
