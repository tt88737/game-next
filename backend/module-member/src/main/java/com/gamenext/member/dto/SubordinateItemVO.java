package com.gamenext.member.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class SubordinateItemVO {

    private Long memberId;
    private String usernameMasked;
    private Integer vipLevel;
    private Integer level;
    private BigDecimal totalDeposit;
    private BigDecimal totalBet;
    private LocalDateTime createdAt;
    private LocalDateTime lastLoginTime;
    private Boolean firstRecharged;
}
