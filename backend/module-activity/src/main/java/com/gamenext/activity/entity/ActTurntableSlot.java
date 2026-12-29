package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("act_turntable_slot")
public class ActTurntableSlot {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Integer slotNo;
    private String label;
    private BigDecimal rewardAmount;
    private Integer weight;
    private Integer status;
    private LocalDateTime updateTime;
}
