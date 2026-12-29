package com.gamenext.member.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class RiskPenaltyRecordVO {

    private Long id;
    private Long userId;
    private String username;
    private String penaltyType;
    private BigDecimal amountDeducted;
    private String reason;
    private String operatorName;
    private LocalDateTime createdAt;
}
