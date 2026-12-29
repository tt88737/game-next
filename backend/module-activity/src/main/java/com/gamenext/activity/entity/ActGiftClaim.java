package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("act_gift_claim")
public class ActGiftClaim {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long codeId;

    private String code;

    private Long userId;

    private BigDecimal rewardAmount;

    private String orderNo;

    private LocalDateTime createTime;
}
