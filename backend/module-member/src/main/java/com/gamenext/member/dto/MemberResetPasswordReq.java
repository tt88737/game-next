package com.gamenext.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class MemberResetPasswordReq {

    @NotBlank(message = "新密码不能为空")
    @Size(min = 6, max = 64, message = "密码长度须在 6-64 位之间")
    private String newPassword;
}
