package com.gamenext.system.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AuditLogRollbackReq {

    private Boolean confirm;

    @Size(max = 12, message = "动态验证码长度非法")
    private String totpCode;

    @Size(max = 255, message = "回滚原因长度不能超过 255")
    private String reason;
}
