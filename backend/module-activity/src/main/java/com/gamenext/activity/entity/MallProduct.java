package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("mall_product")
public class MallProduct {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String title;

    private Integer kind;

    private String coverUrl;

    private Long scoreCost;

    private Integer stock;

    private Integer taskNum;

    private Integer soldNum;

    private BigDecimal prizeCash;

    private String presetCode;

    private String winCode;

    private Long winnerUserId;

    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
