package com.gamenext.finance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("finance_safe_account")
public class FinanceSafeAccount {

    @TableId(type = IdType.INPUT)
    private Long userId;

    private BigDecimal balance;

    private BigDecimal totalInterest;

    private LocalDateTime updateTime;
}
