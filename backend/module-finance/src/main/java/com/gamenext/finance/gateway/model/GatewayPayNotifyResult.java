package com.gamenext.finance.gateway.model;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
public class GatewayPayNotifyResult {
    private boolean verified;
    private int verifyStatus;
    private String notifyId;
    private String orderNo;
    private String thirdPartyOrderNo;
    private BigDecimal paidAmount;
    private boolean paidSuccess;
    private LocalDateTime paidTime;
    private String responseBody;
    private String errorMsg;
}
