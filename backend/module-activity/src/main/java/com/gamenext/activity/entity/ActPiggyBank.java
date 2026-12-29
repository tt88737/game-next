package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("act_piggy_bank")
public class ActPiggyBank {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private BigDecimal savedAmount;

    private BigDecimal totalClaimed;

    private LocalDateTime updatedAt;
}
