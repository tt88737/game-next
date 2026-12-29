package com.gamenext.game.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ThirdRoundVO {

    private Long id;
    private String roundOrderNo;
    private Long userId;
    private String gameCode;
    private String providerCode;
    private BigDecimal betAmount;
    private BigDecimal winAmount;
    private String outcome;
    private Integer status;
    private String externalRoundId;
    private String externalTxId;
    private String sessionId;
    private BigDecimal validBetAmount;
    private String currency;
    private LocalDateTime settleTime;
    private LocalDateTime createTime;
}
