package com.gamenext.report.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class GameReportVO {

    private String gameType;
    private String gameCode;
    private String gameName;
    private Long betCount;
    private Long playerCount;
    private BigDecimal validBet;
    private BigDecimal winAmount;
    private BigDecimal netProfit;
    private BigDecimal rtp;
}
