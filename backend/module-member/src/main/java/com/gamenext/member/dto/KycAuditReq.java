package com.gamenext.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class KycAuditReq {

    @NotBlank(message = "审核结果不能为空")
    private String decision; // APPROVED / REJECTED

    @Size(max = 255, message = "驳回原因长度不能超过 255")
    private String rejectReason;
}
