package com.gamenext.member.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class RebateRecordVO {

    private Long id;
    private String orderNo;
    private Long beneficiaryId;
    private String beneficiaryAccount;
    private Long fromUserId;
    private String fromAccount;
    private Integer distance;
    private String gameKind;
    private BigDecimal betAmount;
    private BigDecimal rebateRate;
    private BigDecimal rebateAmount;
    private LocalDateTime createTime;
}
