package com.gamenext.member.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class AgentDirectQueryVO {

    private Long agentUserId;
    private String agentAccount;
    private String inviteCode;
    private Integer vipLevel;
    private long directCount;
    private long teamCount;
    private BigDecimal totalRecharge;
    private BigDecimal totalWithdraw;
    private BigDecimal totalValidBet;
    private BigDecimal totalWinAmount;
    private BigDecimal netProfitLoss;
    private BigDecimal turnoverRebate;
    private BigDecimal profitRebate;
    private BigDecimal totalEarnedRebate;
    private BigDecimal pendingRebate;
    private BigDecimal totalClaimedRebate;
    private List<DirectMemberItemVO> directMembers;

    @Data
    public static class DirectMemberItemVO {
        private Long userId;
        private String account;
        private String nickname;
        private Integer vipLevel;
        private BigDecimal totalRecharge;
        private BigDecimal totalWithdraw;
        private BigDecimal totalValidBet;
        private BigDecimal totalWinAmount;
        private BigDecimal netProfitLoss;
        private LocalDateTime createTime;
    }
}
