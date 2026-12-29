package com.gamenext.system.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ReplenishmentCreateReq {

    private Long userId;
    private String username;
    private String rechargeOrderNo;

    @NotBlank(message = "UTR 流水号不能为空")
    private String utrNo;

    private String channelCode;

    @NotNull(message = "补单金额不能为空")
    @DecimalMin(value = "0.0001", message = "补单金额必须大于 0")
    private BigDecimal amount;

    private String proofUrl;
}
