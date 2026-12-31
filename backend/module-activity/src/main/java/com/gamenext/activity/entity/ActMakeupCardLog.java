package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("act_makeup_card_log")
public class ActMakeupCardLog {

    public static final String BIZ_RECHARGE_GIFT = "RECHARGE_GIFT";
    public static final String BIZ_CHECK_IN_MAKEUP = "CHECK_IN_MAKEUP";

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String bizType;
    private String bizKey;
    private Integer delta;
    private Integer balanceAfter;
    private String remark;
    private LocalDateTime createTime;
}
