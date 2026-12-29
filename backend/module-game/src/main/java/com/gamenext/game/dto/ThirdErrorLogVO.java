package com.gamenext.game.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ThirdErrorLogVO {

    private Long id;
    private String providerCode;
    private String apiAction;
    private String direction;
    private String requestUrl;
    private String traceId;
    private Long userId;
    private String roundOrderNo;
    private Integer httpStatus;
    private String errorCode;
    private String errorMsg;
    private String requestBody;
    private String responseBody;
    private Long latencyMs;
    private Integer alertStatus;
    private LocalDateTime createTime;
}
