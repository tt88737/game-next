package com.gamenext.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class SysAuditLogVO {

    private Long id;
    private Long operatorId;
    private String operatorName;
    private String module;
    private String action;
    private String targetType;
    private String targetId;
    private Boolean hasSnapshot;
    private Long rollbackOfId;
    private String requestMethod;
    private String requestUri;
    private String requestParams;
    private String clientIp;
    private Integer status;
    private String errorMsg;
    private Long costMs;
    private LocalDateTime createTime;
}
