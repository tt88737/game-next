package com.gamenext.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ForgetPasswordReq {

    @NotBlank(message = "账号不能为空")
    private String account;

    @NotBlank(message = "预留手机号或邮箱不能为空")
    private String contact;

    @NotBlank(message = "新密码不能为空")
    @Size(min = 6, max = 64, message = "新密码长度需在 6~64 位之间")
    private String newPassword;

    private String otpCode;
}
