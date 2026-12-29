package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("act_task_claim")
public class ActTaskClaim {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long taskId;

    private String taskCode;

    private Long userId;

    private String periodKey;

    private BigDecimal rewardAmount;

    private String orderNo;

    private LocalDateTime createTime;
}
