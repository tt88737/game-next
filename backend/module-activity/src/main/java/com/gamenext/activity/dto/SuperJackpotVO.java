package com.gamenext.activity.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class SuperJackpotVO {

    private Long id;
    private String gameCode;
    private BigDecimal betAmount;
    private BigDecimal winMultiplier;
    private BigDecimal bonusAmount;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime claimedAt;
}
