package com.gamenext.common.security;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Collections;
import java.util.List;

/**
 * 当前登录主体信息（统一承载管理端与 H5 端用户）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LoginUser {

    public static final String TYPE_ADMIN = "ADMIN";
    public static final String TYPE_H5 = "H5";

    private Long userId;
    private String account;
    private String userType;
    private List<String> roles = Collections.emptyList();
}
