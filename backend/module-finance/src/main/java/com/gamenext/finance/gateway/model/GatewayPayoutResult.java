package com.gamenext.finance.gateway.model;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class GatewayPayoutResult {
    public static final String STATUS_PROCESSING = "PROCESSING";
    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_FAILED = "FAILED";

    private boolean accepted;
    private String syncFinalStatus;
    private String thirdPartyOrderNo;
    private String errorMsg;
}
