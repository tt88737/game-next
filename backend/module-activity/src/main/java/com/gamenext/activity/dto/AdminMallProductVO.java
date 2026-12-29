package com.gamenext.activity.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class AdminMallProductVO {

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
