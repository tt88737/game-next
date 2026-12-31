package com.gamenext.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_audit_log")
public class SysAuditLog {

    @TableId(type = IdType.AUTO)
    private Long id;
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
    private LocalDateTime createTime;
}
