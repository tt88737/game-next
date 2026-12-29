package com.gamenext.activity.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class SuperJackpotAdminVO {

    private Long id;
    private Long userId;
    private String username;
    private String gameCode;
    private BigDecimal betAmount;
    private BigDecimal winMultiplier;
    private BigDecimal bonusAmount;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime claimedAt;
}
