package com.gamenext.game.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class AdminProviderSaveReq {

    @NotBlank(message = "厂商编码不能为空")
    private String providerCode;

    @NotBlank(message = "厂商名称不能为空")
    private String providerName;

    private String apiGateway;
    private String merchantCode;

    @NotNull(message = "抽成费率不能为空")
    @DecimalMin(value = "0.0", message = "抽成费率不能小于0")
    @DecimalMax(value = "1.0", message = "抽成费率不能大于1")
    private BigDecimal feeRate;

    @NotNull(message = "排序不能为空")
    private Integer sortOrder;

    @NotNull(message = "状态不能为空")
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
}
