package com.gamenext.member.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class TotpCodeReq {

    @NotBlank(message = "动态验证码不能为空")
    private String code;
}
