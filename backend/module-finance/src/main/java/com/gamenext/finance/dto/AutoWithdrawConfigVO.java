package com.gamenext.finance.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AutoWithdrawConfigVO {

    private Boolean enabled;
    private BigDecimal maxAmount;
}
