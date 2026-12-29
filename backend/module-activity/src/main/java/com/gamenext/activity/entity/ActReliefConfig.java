package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("act_relief_config")
public class ActReliefConfig {

    @TableId(type = IdType.AUTO)
    private Long id;

    private BigDecimal minLossAmount;

    private BigDecimal rewardAmount;

    private Integer sortOrder;

    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
