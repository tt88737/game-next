package com.gamenext.member.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class WashRecordVO {

    private Long id;
    private String orderNo;
    private Long userId;
    private String memberAccount;
    private BigDecimal betAmount;
    private BigDecimal washRate;
    private BigDecimal washAmount;
    private Integer vipLevel;
    private LocalDateTime createTime;
}
