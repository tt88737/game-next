package com.gamenext.game.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class H5BetHistoryVO {

    private Long id;
    private String orderNo;
    private String gameType;
    private String gameCode;
    private String gameName;
    private String playContent;
    private BigDecimal betAmount;
    private BigDecimal winAmount;
    private BigDecimal netAmount;
    private Integer status;
    private LocalDateTime createTime;
}
