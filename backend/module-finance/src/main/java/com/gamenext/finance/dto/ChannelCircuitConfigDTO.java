package com.gamenext.finance.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChannelCircuitConfigDTO {

    private Boolean enabled;
    private BigDecimal minRate;
    private Integer minSamples;
    private Integer cooldownMinutes;
    private Boolean tgAlertEnabled;
    private String tgChatId;
}
