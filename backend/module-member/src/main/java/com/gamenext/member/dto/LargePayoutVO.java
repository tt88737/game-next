package com.gamenext.member.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LargePayoutVO {

    private Long betId;
    private Long userId;
    private String username;
    private String gameCode;
    private BigDecimal betAmount;
    private BigDecimal payoutAmount;
    private LocalDateTime createdAt;
}
