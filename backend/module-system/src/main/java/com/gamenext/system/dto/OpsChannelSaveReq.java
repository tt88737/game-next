package com.gamenext.system.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class OpsChannelSaveReq {

    private Long id;

    @NotBlank(message = "渠道编码不能为空")
    @Size(max = 32, message = "渠道编码长度不能超过 32")
    private String channelCode;

    @NotBlank(message = "渠道名称不能为空")
    @Size(max = 64, message = "渠道名称长度不能超过 64")
    private String channelName;

    @Size(max = 255, message = "推广域名长度不能超过 255")
    private String domainUrl;

    @DecimalMin(value = "0.00", message = "投放成本不能为负数")
    private BigDecimal adCost;

    private Integer status;
}
