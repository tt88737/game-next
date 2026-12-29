package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("act_task_config")
public class ActTaskConfig {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String taskCode;

    /**
     * DAILY / WEEKLY
     */
    private String taskType;

    private String title;

    private BigDecimal targetBet;

    private BigDecimal rewardAmount;

    private BigDecimal turnoverMultiplier;

    private BigDecimal dailyBudgetLimit;

    private Integer sortOrder;

    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
