package com.gamenext.finance.gateway.model;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class GatewayPayRequest {
    private String orderNo;
    private BigDecimal amount;
    private String currency;
    private Long userId;
    private String clientIp;
    private String notifyUrl;
    private String returnUrl;
    private String remark;
}
