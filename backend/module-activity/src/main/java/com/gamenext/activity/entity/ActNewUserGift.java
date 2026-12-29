package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("act_new_user_gift")
public class ActNewUserGift {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Integer gearNo;

    private BigDecimal requiredBet;

    private BigDecimal rewardAmount;

    private Integer status;

    private String auditBy;

    private LocalDateTime auditTime;

    private String remark;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
