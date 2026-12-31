package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("act_reward_claim")
public class ActRewardClaim {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String actType;

    private String periodKey;

    private Integer gearNo;

    private BigDecimal rewardAmount;

    private String rewardDesc;

    private String orderNo;

    private String deviceFp;

    private String claimIp;

    private String deviceUniqueKey;

    private LocalDateTime createTime;
}
