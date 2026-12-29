package com.gamenext.game.gateway.transfer;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 三方游戏拉单统一注单项。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ThirdGameOrderItem {

    private String roundOrderNo;
    private String externalRoundId;
    private String externalTxId;
    private Long userId;
    private String gameCode;
    private BigDecimal betAmount;
    private BigDecimal validBetAmount;
    private BigDecimal winAmount;
    private String outcome;
    private String currency;
    private LocalDateTime betTime;
    private LocalDateTime settleTime;
    private String rawPayload;
}
