package com.gamenext.finance.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class FinanceGatewayNotifyLogVO {
    private Long id;
    private String notifyId;
    private String bizType;
    private String channelCode;
    private String orderNo;
    private String thirdPartyOrderNo;
    private String clientIp;
    private String requestHeaders;
    private String requestBody;
    private Integer verifyStatus;
    private Integer processStatus;
    private String errorMsg;
    private String responseBody;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
