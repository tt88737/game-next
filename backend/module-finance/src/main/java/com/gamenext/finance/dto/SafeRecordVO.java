package com.gamenext.finance.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class SafeRecordVO {

    private Long id;
    private String bizNo;
    private Long userId;
    private String memberAccount;
    private String recordType;
    private BigDecimal amount;
    private BigDecimal balanceAfter;
    private String remark;
    private LocalDateTime createTime;
}
