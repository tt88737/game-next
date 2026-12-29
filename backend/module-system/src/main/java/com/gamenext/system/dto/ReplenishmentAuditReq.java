package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ReplenishmentAuditReq {

    @NotBlank(message = "审核动作不能为空")
    private String action;

    private String auditRemark;
}
