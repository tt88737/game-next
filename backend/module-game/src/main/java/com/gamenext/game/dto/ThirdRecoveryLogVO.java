package com.gamenext.game.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ThirdRecoveryLogVO {

    private Long id;
    private String recoveryNo;
    private Long userId;
    private String username;
    private String providerCode;
    private BigDecimal amount;
    private String status;
    private String operatorName;
    private String remark;
    private LocalDateTime createTime;
}
