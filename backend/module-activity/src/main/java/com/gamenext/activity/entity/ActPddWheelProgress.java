package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("act_pdd_wheel_progress")
public class ActPddWheelProgress {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Integer roundNo;

    private BigDecimal targetAmount;

    private BigDecimal currentAmount;

    private Integer spinsLeft;

    private Integer lastSubCount;

    /**
     * 0进行中 / 1可领 / 2已领
     */
    private Integer status;

    private BigDecimal recentPrize;

    private String orderNo;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
