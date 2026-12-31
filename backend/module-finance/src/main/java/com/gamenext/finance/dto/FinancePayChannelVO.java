package com.gamenext.finance.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class FinancePayChannelVO {
    private Long id;
    private String channelCode;
    private String channelName;
    private String channelType;
    private String bizScene;
    private String gatewayCode;
    private String currency;
    private String merchantId;
    private String apiBaseUrl;
    private String gatewayConfigJson;
    private String notifyUrl;
    private String returnUrl;
    private String ipWhitelist;
    private String accountName;
    private String accountNo;
    private BigDecimal minAmount;
    private BigDecimal maxAmount;
    private BigDecimal bonusRate;
    private BigDecimal feeRate;
    private BigDecimal fixedFee;
    private BigDecimal dailyLimit;
    private Integer weight;
    private Integer failThreshold;
    private Integer consecutiveFails;
    private LocalDateTime circuitOpenUntil;
    private BigDecimal successRate1h;
    private Integer degradedFromWeight;
    private LocalDateTime lastAlertAt;
    private String bonusTiersJson;
    private Double successRate24h;
    private Boolean circuitOpen;
    private Integer sortOrder;
    private Integer status;
    private String remark;
    private LocalDateTime updateTime;
}
