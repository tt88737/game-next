package com.gamenext.report.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class CohortReportVO {

    private String regDate;
    private long regCount;
    private long d1Count;
    private long d3Count;
    private long d7Count;
    private long d14Count;
    private long d30Count;
    private BigDecimal d1Rate;
    private BigDecimal d3Rate;
    private BigDecimal d7Rate;
    private BigDecimal d14Rate;
    private BigDecimal d30Rate;
}
