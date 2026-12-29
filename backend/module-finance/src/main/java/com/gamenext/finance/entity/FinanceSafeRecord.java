package com.gamenext.finance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("finance_safe_record")
public class FinanceSafeRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String bizNo;

    private Long userId;

    private String recordType;

    private BigDecimal amount;

    private BigDecimal balanceAfter;

    private String remark;

    private LocalDateTime createTime;
}
