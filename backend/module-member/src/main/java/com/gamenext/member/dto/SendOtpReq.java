package com.gamenext.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class SendOtpReq {

    @NotBlank(message = "验证码场景不能为空")
    @Size(max = 32, message = "验证码场景长度不能超过 32")
    private String scene;

    @NotBlank(message = "接收手机号或邮箱不能为空")
    @Size(max = 120, message = "接收目标长度不能超过 120")
    private String target;
}
