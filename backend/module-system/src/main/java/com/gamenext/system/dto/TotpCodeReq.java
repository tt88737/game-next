package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class TotpCodeReq {

    @NotBlank(message = "验证码不能为空")
    private String code;
}
