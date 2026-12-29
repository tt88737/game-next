package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("act_tier_config")
public class ActTierConfig {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String actCode;
    private Integer tierNo;
    private String tierName;
    private BigDecimal thresholdAmount;
    private BigDecimal rewardAmount;
    private Integer status;
    private LocalDateTime updateTime;
}
