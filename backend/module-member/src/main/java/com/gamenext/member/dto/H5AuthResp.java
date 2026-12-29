package com.gamenext.member.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class H5AuthResp {

    private String token;
    private Long userId;
    private String account;
    private String nickname;
    private String inviteCode;

    public H5AuthResp(String token, Long userId, String account, String nickname) {
        this.token = token;
        this.userId = userId;
        this.account = account;
        this.nickname = nickname;
    }
}
