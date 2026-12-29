package com.gamenext.finance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("finance_recharge_order")
public class FinanceRechargeOrder {

    public static final int STATUS_PENDING = 0;
    public static final int STATUS_APPROVED = 1;
    public static final int STATUS_REJECTED = 2;
    public static final int STATUS_CLOSED = 3;
    public static final int STATUS_FAILED = 4;

    @TableId(type = IdType.AUTO)
    private Long id;
    private String orderNo;
    private Long userId;
    private BigDecimal amount;
    private String channelName;
    private Long channelId;
    private String channelCode;
    private BigDecimal payAmount;
    private BigDecimal bonusAmount;
    private BigDecimal feeAmount;
    private String thirdPartyOrderNo;
    private String payActionType;
    private String payUrl;
    private String payPayloadJson;
    private LocalDateTime expireTime;
    private LocalDateTime paidTime;
    private String notifyStatus;
    private String clientIp;
    private Integer status;
    private String auditBy;
    private LocalDateTime auditTime;
    private String remark;
    private LocalDateTime createTime;
}
