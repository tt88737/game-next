package com.gamenext.finance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("finance_pay_channel")
public class FinancePayChannel {

    @TableId(type = IdType.AUTO)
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
    @TableField("success_rate_1h")
    private BigDecimal successRate1h;
    private Integer degradedFromWeight;
    private LocalDateTime lastAlertAt;
    private String bonusTiersJson;
    private Integer sortOrder;
    private Integer status;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
