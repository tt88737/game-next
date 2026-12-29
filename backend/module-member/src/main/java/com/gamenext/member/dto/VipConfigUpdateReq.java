package com.gamenext.member.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class VipConfigUpdateReq {

    @Size(max = 32, message = "等级名称长度不能超过 32")
    private String levelName;

    @Min(value = 0, message = "所需经验不能为负数")
    private Long requiredExp;

    @DecimalMin(value = "0", message = "晋级礼金不能为负数")
    private BigDecimal upgradeBonus;

    @DecimalMin(value = "0", message = "周礼金不能为负数")
    private BigDecimal weeklyBonus;

    @DecimalMin(value = "0", message = "月礼金不能为负数")
    private BigDecimal monthlyBonus;

    @DecimalMin(value = "0", message = "洗码比例不能为负数")
    @DecimalMax(value = "1", message = "洗码比例不能大于 1")
    private BigDecimal washRate;
}
