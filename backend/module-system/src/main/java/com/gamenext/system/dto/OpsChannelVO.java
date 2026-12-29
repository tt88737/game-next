package com.gamenext.system.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class OpsChannelVO {

    private Long id;

    private String channelCode;

    private String channelName;

    private String domainUrl;

    private BigDecimal adCost;

    private Integer status;

    private Long registerCount;

    private BigDecimal rechargeTotal;

    private BigDecimal roiPercent;

    private LocalDateTime createdAt;
}
