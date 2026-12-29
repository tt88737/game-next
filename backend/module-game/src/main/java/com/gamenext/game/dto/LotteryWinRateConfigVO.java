package com.gamenext.game.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class LotteryWinRateConfigVO {

    private Long id;
    private String gameKind;
    private String controlMode;
    private BigDecimal targetKillRate;
    private BigDecimal minPoolBet;
    private Integer status;
    private LocalDateTime updateTime;
}
