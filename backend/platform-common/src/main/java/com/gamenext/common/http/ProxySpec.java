package com.gamenext.common.http;

import org.springframework.util.StringUtils;

/**
 * 三方 HTTP 请求代理配置。
 */
public record ProxySpec(String host, int port, String username, String password) {

    public boolean isValid() {
        return StringUtils.hasText(host) && port > 0 && port <= 65535;
    }

    public boolean hasAuth() {
        return StringUtils.hasText(username);
    }
}
