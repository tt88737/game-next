package com.gamenext.finance.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class WalletVO {

    private Long userId;
    private BigDecimal balance;
    private BigDecimal frozenBalance;
    private BigDecimal requiredTurnover;
    private LocalDateTime updateTime;
}
