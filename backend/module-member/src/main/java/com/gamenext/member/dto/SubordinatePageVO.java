package com.gamenext.member.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SubordinatePageVO {

    private List<SubordinateItemVO> records;
    private long total;
    private long page;
    private long size;
    private BigDecimal todayTeamDeposit;
    private BigDecimal todayTeamBet;
}
