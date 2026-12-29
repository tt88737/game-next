package com.gamenext.member.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class RiskPenaltyCreateReq {

    @NotNull(message = "会员ID不能为空")
    private Long userId;

    @NotBlank(message = "处罚类型不能为空")
    @Size(max = 32, message = "处罚类型长度不能超过 32")
    private String penaltyType;

    @DecimalMin(value = "0.00", message = "扣款金额不能小于 0")
    private BigDecimal amountDeducted;

    @Size(max = 255, message = "处罚原因长度不能超过 255")
    private String reason;

    private Boolean addToBlacklist;
}
