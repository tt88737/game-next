package com.gamenext.member.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

@Data
@TableName("member_vip_config")
public class MemberVipConfig {

    @TableId(type = IdType.INPUT)
    private Integer levelId;
    private String levelName;
    private Long requiredExp;
    private BigDecimal upgradeBonus;
    private BigDecimal weeklyBonus;
    private BigDecimal monthlyBonus;
    private BigDecimal washRate;
}
