package com.gamenext.activity.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ActTurntableSlotVO {
    private Long id;
    private Integer slotNo;
    private String label;
    private BigDecimal rewardAmount;
    private Integer weight;
    private Integer status;
    private LocalDateTime updateTime;
}
