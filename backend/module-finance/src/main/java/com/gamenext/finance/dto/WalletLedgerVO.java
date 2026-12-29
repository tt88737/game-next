package com.gamenext.finance.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class WalletLedgerVO {

    private Long id;
    private String ledgerNo;
    private Long userId;
    private String memberAccount;
    private String bizType;
    private String bizOrderNo;
    private BigDecimal delta;
    private BigDecimal balanceBefore;
    private BigDecimal balanceAfter;
    private String remark;
    private LocalDateTime createTime;
}
