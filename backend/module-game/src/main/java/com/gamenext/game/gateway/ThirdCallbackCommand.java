package com.gamenext.game.gateway;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ThirdCallbackCommand {

    private String action;
    private String externalTxId;
    private String roundOrderNo;
    private String externalRoundId;
    private String sessionId;
    private Long userId;
    private String gameCode;
    private BigDecimal amount;
    private BigDecimal betAmount;
    private BigDecimal winAmount;
    private BigDecimal validBetAmount;
    private String currency;
}
