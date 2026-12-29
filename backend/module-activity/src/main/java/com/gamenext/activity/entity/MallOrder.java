package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("mall_order")
public class MallOrder {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String orderNo;

    private Long userId;

    private Long productId;

    private String productTitle;

    private Integer kind;

    private Long scoreSpent;

    private Integer quantity;

    private String ticketCodes;

    private String receiverInfo;

    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
