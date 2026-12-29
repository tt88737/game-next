package com.gamenext.member.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class WashInfoVO {

    private Integer vipLevel;
    private BigDecimal washRate;
    private BigDecimal pendingBetAmount;
    private BigDecimal estimatedWashAmount;
    private BigDecimal minClaimAmount;
    private BigDecimal totalWashedAmount;
    private Boolean canClaim;
}
