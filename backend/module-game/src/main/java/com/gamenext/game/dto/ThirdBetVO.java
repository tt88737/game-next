package com.gamenext.game.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ThirdBetVO {

    private Long id;
    private String roundOrderNo;
    private Long userId;
    private String username;
    private String providerCode;
    private String gameCode;
    private String gameName;
    private String categoryCode;
    private BigDecimal betAmount;
    private BigDecimal validBetAmount;
    private BigDecimal winAmount;
    private String outcome;
    private Integer status;
    private String currency;
    private String externalRoundId;
    private LocalDateTime createTime;
    private LocalDateTime settleTime;
}
