package com.gamenext.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AgentApplyReq {

    @NotBlank(message = "联系方式不能为空")
    @Size(max = 128, message = "联系方式长度不能超过 128")
    private String contactInfo;

    @NotBlank(message = "推广计划不能为空")
    @Size(max = 512, message = "推广计划长度不能超过 512")
    private String promoPlan;
}
