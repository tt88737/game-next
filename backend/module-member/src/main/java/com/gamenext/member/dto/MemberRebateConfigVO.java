package com.gamenext.member.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class MemberRebateConfigVO {
    private Long id;
    private Integer levelNo;
    private String levelName;
    private BigDecimal rebateRate;
    private Integer status;
    private LocalDateTime updateTime;
}
