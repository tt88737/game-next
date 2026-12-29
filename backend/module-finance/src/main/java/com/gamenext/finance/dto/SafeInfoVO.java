package com.gamenext.finance.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SafeInfoVO {

    private Long userId;
    private BigDecimal safeBalance;
    private BigDecimal totalInterest;
    private BigDecimal walletBalance;
    private BigDecimal dailyRate;
    private BigDecimal minTransferIn;
    private LocalDateTime updateTime;
}
