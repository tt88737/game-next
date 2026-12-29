package com.gamenext.game.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class LotteryBetVO {

    private Long id;
    private String orderNo;
    private Long userId;
    private String memberAccount;
    private String gameKind;
    private String roomCode;
    private String issueNo;
    private String playCode;
    private String betContent;
    private BigDecimal betAmount;
    private BigDecimal feeAmount;
    private BigDecimal realBetAmount;
    private BigDecimal odds;
    private BigDecimal winAmount;
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime settleTime;
}
