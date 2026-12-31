package com.gamenext.common.audit;

import lombok.Data;

/**
 * 跨模块传递的审计日志记录 DTO。
 */
@Data
public class AuditLogRecord {

    private Long operatorId;
    private String operatorName;
    private String module;
    private String action;
    private String targetType;
    private String targetId;
    private String requestMethod;
    private String requestUri;
    private String requestParams;
    private String beforeJson;
    private String afterJson;
    private Long rollbackOfId;
    private String clientIp;
    private Integer status;
    private String errorMsg;
    private Long costMs;
}
