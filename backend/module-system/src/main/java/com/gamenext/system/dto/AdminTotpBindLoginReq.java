package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AdminTotpBindLoginReq {

    @NotBlank(message = "绑定令牌不能为空")
    private String bindToken;

    @NotBlank(message = "谷歌二步验证码不能为空")
    private String totpCode;
}
