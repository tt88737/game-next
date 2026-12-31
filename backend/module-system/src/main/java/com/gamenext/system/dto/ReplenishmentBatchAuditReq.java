package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class ReplenishmentBatchAuditReq {

    @NotEmpty(message = "请选择要处理的补单记录")
    @Size(max = 100, message = "单次批量操作最多支持 100 条")
    private List<Long> ids;

    @NotBlank(message = "审核动作不能为空")
    private String action;

    @Size(max = 255, message = "审核备注不能超过 255 个字符")
    private String auditRemark;
}
