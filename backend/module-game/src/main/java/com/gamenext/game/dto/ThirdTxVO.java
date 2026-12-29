package com.gamenext.game.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ThirdTxVO {

    private Long id;
    private String providerCode;
    private String externalTxId;
    private String roundOrderNo;
    private String externalRoundId;
    private Long userId;
    private String username;
    private String gameCode;
    private String action;
    private BigDecimal amount;
    private BigDecimal balanceAfter;
    private Integer status;
    private LocalDateTime createTime;
}
