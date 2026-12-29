package com.gamenext.member.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class WakeupRadarItemVO {

    private Long userId;
    private String account;
    private String nickname;
    private Integer vipLevel;
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime lastLoginTime;
    private BigDecimal historyRecharge;
    private BigDecimal balance;
    private Long inactiveDays;
}
