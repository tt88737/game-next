package com.gamenext.activity.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ActGiftCodeVO {
    private Long id;
    private String batchNo;
    private String code;
    private String title;
    private BigDecimal rewardAmount;
    private Integer totalCount;
    private Integer remainingCount;
    private LocalDateTime expireTime;
    private Integer status;
    private LocalDateTime createTime;
}
