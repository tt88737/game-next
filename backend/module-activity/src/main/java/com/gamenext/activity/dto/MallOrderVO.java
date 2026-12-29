package com.gamenext.activity.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class MallOrderVO {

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
