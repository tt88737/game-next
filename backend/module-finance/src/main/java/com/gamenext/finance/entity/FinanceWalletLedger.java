package com.gamenext.finance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("finance_wallet_ledger")
public class FinanceWalletLedger {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String ledgerNo;
    private Long userId;
    private String bizType;
    private String bizOrderNo;
    private BigDecimal delta;
    private BigDecimal balanceBefore;
    private BigDecimal balanceAfter;
    private String remark;
    private LocalDateTime createTime;
}
