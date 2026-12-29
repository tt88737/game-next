package com.gamenext.game.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ThirdHighWinAlertVO {

    private Long id;
    private String roundOrderNo;
    private Long userId;
    private String username;
    private String account;
    private String providerCode;
    private String gameCode;
    private String gameName;
    private BigDecimal betAmount;
    private BigDecimal winAmount;
    private BigDecimal netProfit;
    private BigDecimal multiplier;
    private String outcome;
    private String currency;
    private LocalDateTime createTime;
    private LocalDateTime settleTime;
}
