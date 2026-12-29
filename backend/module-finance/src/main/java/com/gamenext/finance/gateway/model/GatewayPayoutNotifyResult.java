package com.gamenext.finance.gateway.model;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class GatewayPayoutNotifyResult {
    private boolean verified;
    private int verifyStatus;
    private String notifyId;
    private String orderNo;
    private String thirdPartyOrderNo;
    private boolean payoutSuccess;
    private LocalDateTime paidTime;
    private String responseBody;
    private String errorMsg;
}
