package com.gamenext.finance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("finance_withdraw_order")
public class FinanceWithdrawOrder {

    public static final int STATUS_PENDING = 0;
    public static final int STATUS_APPROVED = 1;
    public static final int STATUS_REJECTED = 2;
    public static final int STATUS_PAYING = 3;
    public static final int STATUS_PAID = 4;
    public static final int STATUS_PAY_FAILED = 5;

    @TableId(type = IdType.AUTO)
    private Long id;
    private String orderNo;
    private Long userId;
    private Long bankCardId;
    private String bankSnapshotJson;
    private BigDecimal amount;
    private BigDecimal feeAmount;
    private BigDecimal actualAmount;
    private Long channelId;
    private String channelCode;
    private String thirdPartyOrderNo;
    private String payoutStatus;
    private String payoutErrorMsg;
    private LocalDateTime paidTime;
    private Integer status;
    private String auditBy;
    private LocalDateTime auditTime;
    private Long lockAdminId;
    private String lockAdminName;
    private LocalDateTime lockedAt;
    private String riskStatus;
    private String riskRemark;
    private String remark;
    private LocalDateTime createTime;
}
