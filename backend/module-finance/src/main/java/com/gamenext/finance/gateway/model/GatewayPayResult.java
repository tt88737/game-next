package com.gamenext.finance.gateway.model;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class GatewayPayResult {
    private boolean success;
    private String thirdPartyOrderNo;
    private String payActionType;
    private String payUrl;
    private String payPayloadJson;
    private LocalDateTime expireTime;
    private String errorMsg;
}
