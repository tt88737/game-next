package com.gamenext.finance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("finance_discount_gift_record")
public class FinanceDiscountGiftRecord {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String batchNo;
    private Long userId;
    private String username;
    private String discountType;
    private BigDecimal amount;
    private BigDecimal turnoverMultiplier;
    private BigDecimal requiredTurnover;
    private String operatorName;
    private String remark;
    private LocalDateTime createTime;
}
