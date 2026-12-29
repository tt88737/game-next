package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("act_super_jackpot")
public class ActSuperJackpot {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String gameCode;

    private BigDecimal betAmount;

    private BigDecimal winMultiplier;

    private BigDecimal bonusAmount;

    private String status;

    private String sourceOrderNo;

    private LocalDateTime createdAt;

    private LocalDateTime claimedAt;
}
