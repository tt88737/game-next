package com.gamenext.game.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ThirdStrandedBalanceVO {

    private Long id;
    private Long userId;
    private String username;
    private String providerCode;
    private BigDecimal balance;
    private LocalDateTime updateTime;
}
