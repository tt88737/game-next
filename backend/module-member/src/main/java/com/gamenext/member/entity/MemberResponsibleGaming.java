package com.gamenext.member.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("member_responsible_gaming")
public class MemberResponsibleGaming {

    @TableId(type = IdType.INPUT)
    private Long userId;
    private BigDecimal dailyDepositLimit;
    private BigDecimal weeklyDepositLimit;
    private BigDecimal monthlyDepositLimit;
    private BigDecimal dailyLossLimit;
    private LocalDateTime coolingOffUntil;
    private LocalDateTime selfExcludedUntil;
    private String pendingLimitsJson;
    private LocalDateTime updateTime;
}
