package com.gamenext.common.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 大额派奖注单明细 DTO。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LargePayoutDTO {

    private Long betId;
    private Long userId;
    private String gameCode;
    private BigDecimal betAmount;
    private BigDecimal payoutAmount;
    private LocalDateTime createdAt;
}
