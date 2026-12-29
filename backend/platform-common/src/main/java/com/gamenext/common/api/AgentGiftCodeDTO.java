package com.gamenext.common.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 代理自建礼包码 DTO（跨模块传输）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AgentGiftCodeDTO {

    private Long id;
    private String batchNo;
    private String code;
    private String title;
    private BigDecimal rewardAmount;
    private Integer totalCount;
    private Integer remainingCount;
    private Integer status;
    private LocalDateTime expireTime;
    private LocalDateTime createTime;
}
