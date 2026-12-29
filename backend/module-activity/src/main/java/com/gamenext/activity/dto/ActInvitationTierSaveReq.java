package com.gamenext.activity.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ActInvitationTierSaveReq {

    private Long id;

    @NotNull(message = "邀请人数不能为空")
    @Min(value = 1, message = "邀请人数至少为 1")
    private Integer invitedCount;

    @NotNull(message = "最低充值门槛不能为空")
    @DecimalMin(value = "0.00", message = "最低充值门槛不能为负数")
    private BigDecimal minRechargeAmount;

    @NotNull(message = "奖励金额不能为空")
    @DecimalMin(value = "0.01", message = "奖励金额必须大于 0")
    private BigDecimal rewardAmount;

    private Integer status;
}
