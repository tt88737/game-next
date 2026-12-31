package com.gamenext.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class H5RegisterReq {

    @NotBlank(message = "账号不能为空")
    @Size(min = 4, max = 32, message = "账号长度须在 4-32 之间")
    private String account;

    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 64, message = "密码长度须在 6-64 之间")
    private String password;

    private String nickname;

    private String inviteCode;

    @Size(max = 32, message = "渠道编码长度不能超过 32")
    private String channelCode;

    private String deviceFp;

    private Boolean acceptTerms;

    @Size(max = 32, message = "协议版本号长度不能超过 32")
    private String termsVersion;

    @Size(max = 32, message = "隐私政策版本号长度不能超过 32")
    private String privacyVersion;

    @Size(max = 16, message = "语种代码长度不能超过 16")
    private String locale;
}
