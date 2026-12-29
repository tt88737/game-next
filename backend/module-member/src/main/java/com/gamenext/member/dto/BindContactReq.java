package com.gamenext.member.dto;

import lombok.Data;

@Data
public class BindContactReq {

    private String phone;
    private String email;
    private String otpCode;
    private String phoneOtpCode;
    private String emailOtpCode;
}
