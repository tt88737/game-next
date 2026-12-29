package com.gamenext.game.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class GameProviderVO {

    private Long id;
    private String providerCode;
    private String providerName;
    private String apiGateway;
    private String merchantCode;
    private BigDecimal feeRate;
    private Integer sortOrder;
    private Integer status;
    private String remark;
    private String walletMode;
    private String appId;
    private String apiSecret;
    private String callbackSecret;
    private String ipWhitelist;
    private String currency;
    private String lang;
    private String extConfig;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
