package com.gamenext.member.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BrushMonitorItemVO {

    private Long userId;
    private String username;
    private String loginIp;
    private long recentOrderCount;
    private BigDecimal totalBonus;
    private String riskTag;
}
