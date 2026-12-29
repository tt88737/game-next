package com.gamenext.system.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminLoginResp {

    private String token;
    private Long userId;
    private String username;
    private String nickname;
    private List<String> roles;
    private List<String> permissions;
    private Boolean needTotpBind;
    private Boolean needTotpCode;
    private String bindToken;
    private String totpSecret;
    private String otpauthUrl;

    public AdminLoginResp(String token, Long userId, String username, String nickname,
                          List<String> roles, List<String> permissions) {
        this.token = token;
        this.userId = userId;
        this.username = username;
        this.nickname = nickname;
        this.roles = roles;
        this.permissions = permissions;
        this.needTotpBind = false;
        this.needTotpCode = false;
    }
}
