package com.gamenext.member.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("member_wash_pool")
public class MemberWashPool {

    @TableId(type = IdType.INPUT)
    private Long userId;
    private BigDecimal pendingBetAmount;
    private BigDecimal totalWashedAmount;
    private LocalDateTime updateTime;
}
