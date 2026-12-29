package com.gamenext.member.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class PromotionOverviewVO {

    private String inviteCode;
    private Long directCount;
    private Long teamCount;
    private BigDecimal pendingRebate;
    private BigDecimal totalClaimedRebate;
}
