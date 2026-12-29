package com.gamenext.member.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class PartnerTierSaveReq {

    private Long id;

    @NotBlank(message = "阶梯名称不能为空")
    @Size(max = 64, message = "阶梯名称长度不能超过 64")
    private String tierName;

    @NotNull(message = "活跃直属门槛不能为空")
    @Min(value = 1, message = "活跃直属门槛至少为 1")
    private Integer minActiveMembers;

    @NotNull(message = "团队有效投注门槛不能为空")
    @DecimalMin(value = "0", message = "团队有效投注门槛不能为负")
    private BigDecimal minTeamBet;

    @NotNull(message = "达标奖励金额不能为空")
    @DecimalMin(value = "0", message = "达标奖励金额不能为负")
    private BigDecimal bonusAmount;

    private Integer sortOrder = 0;

    @Min(value = 0, message = "状态仅支持 0 或 1")
    @Max(value = 1, message = "状态仅支持 0 或 1")
    private Integer status = 1;
}
