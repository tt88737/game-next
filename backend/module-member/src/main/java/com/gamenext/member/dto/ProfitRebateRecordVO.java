package com.gamenext.member.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ProfitRebateRecordVO {

    private Long id;
    private String periodKey;
    private Long agentUserId;
    private String agentAccount;
    private BigDecimal teamBet;
    private BigDecimal teamWin;
    private BigDecimal netProfitLoss;
    private BigDecimal carryOverPrev;
    private BigDecimal rebateRate;
    private BigDecimal rebateAmount;
    private String status;
    private LocalDateTime createTime;
}
