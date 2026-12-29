package com.gamenext.finance.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class PayChannelSaveReq {

    private Long id;

    @NotBlank(message = "通道编码不能为空")
    private String channelCode;

    @NotBlank(message = "通道名称不能为空")
    private String channelName;

    @NotBlank(message = "通道类型不能为空")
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

    @NotNull(message = "单笔最小金额不能为空")
    @DecimalMin(value = "1", message = "单笔最小金额不能小于 1")
    private BigDecimal minAmount;

    @NotNull(message = "单笔最大金额不能为空")
    @DecimalMin(value = "1", message = "单笔最大金额不能小于 1")
    private BigDecimal maxAmount;

    @NotNull(message = "赠送比例不能为空")
    @DecimalMin(value = "0", message = "赠送比例不能小于 0")
    @DecimalMax(value = "1", message = "赠送比例不能大于 1")
    private BigDecimal bonusRate;

    @DecimalMin(value = "0", message = "费率不能小于 0")
    @DecimalMax(value = "1", message = "费率不能大于 1")
    private BigDecimal feeRate;

    @DecimalMin(value = "0", message = "固定手续费不能小于 0")
    private BigDecimal fixedFee;

    @DecimalMin(value = "0", message = "日限额不能小于 0")
    private BigDecimal dailyLimit;

    @Min(value = 1, message = "权重不能小于 1")
    @Max(value = 100, message = "权重不能大于 100")
    private Integer weight;

    @Min(value = 0, message = "熔断阈值不能小于 0")
    private Integer failThreshold;

    private String bonusTiersJson;

    @NotNull(message = "排序不能为空")
    private Integer sortOrder;

    @NotNull(message = "状态不能为空")
    @Min(value = 0, message = "状态仅支持 0 或 1")
    @Max(value = 1, message = "状态仅支持 0 或 1")
    private Integer status;

    private String remark;
    private LocalDateTime updateTime;
}
