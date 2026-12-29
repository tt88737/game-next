package com.gamenext.member.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class ProfitRebateSettleResp {

    private String periodKey;
    private String prevPeriodKey;
    private BigDecimal rebateRate;
    private boolean dryRun;
    private int settledCount;
    private int carryOverCount;
    private int skippedCount;
    private BigDecimal totalRebateAmount;
    private List<SettleItem> items;

    @Data
    public static class SettleItem {
        private Long agentUserId;
        private String agentAccount;
        private BigDecimal teamBet;
        private BigDecimal teamWin;
        private BigDecimal netProfitLoss;
        private BigDecimal carryOverPrev;
        private BigDecimal effectiveProfit;
        private BigDecimal rebateRate;
        private BigDecimal rebateAmount;
        private String status;
        private boolean alreadySettled;
    }
}
