package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("act_gift_code")
public class ActGiftCode {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String batchNo;

    private String code;

    private String title;

    private BigDecimal rewardAmount;

    private Integer totalCount;

    private Integer remainingCount;

    private LocalDateTime expireTime;

    private Integer status;

    private Long creatorUserId;

    private LocalDateTime createTime;
}
