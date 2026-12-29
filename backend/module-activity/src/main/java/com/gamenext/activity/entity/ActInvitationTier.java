package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("act_invitation_tier")
public class ActInvitationTier {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Integer invitedCount;

    private BigDecimal minRechargeAmount;

    private BigDecimal rewardAmount;

    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
