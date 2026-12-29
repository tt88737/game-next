package com.gamenext.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AgentApplicationAuditReq {

    @NotBlank(message = "审核动作不能为空")
    private String action;

    @Size(max = 255, message = "审核备注长度不能超过 255")
    private String auditRemark;
}
