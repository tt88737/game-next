package com.gamenext.finance.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class RechargeOrderVO {

    private Long id;
    private String orderNo;
    private Long userId;
    private String memberAccount;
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
    private Integer status;
    private String auditBy;
    private LocalDateTime auditTime;
    private String remark;
    private LocalDateTime createTime;
}
