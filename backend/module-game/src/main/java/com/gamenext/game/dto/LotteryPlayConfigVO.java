package com.gamenext.game.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class LotteryPlayConfigVO {

    private Long id;
    private String gameKind;
    private String playCode;
    private String playName;
    private String betOption;
    private BigDecimal odds;
    private BigDecimal minBet;
    private BigDecimal maxBet;
    private BigDecimal periodMaxBet;
    private Integer status;
    private Integer sortOrder;
    private LocalDateTime updateTime;
}
