package com.gamenext.report.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class AgentReportVO {

    private Long userId;
    private String account;
    private String inviteCode;
    private Integer vipLevel;
    private long subCount;
    private BigDecimal teamValidBet;
    private BigDecimal totalEarnedRebate;
}
