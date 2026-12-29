package com.gamenext.common.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * 可信代理客户端真实 IP 解析器。
 * 仅当直连 remoteAddr 属于受信任代理时才采信 X-Forwarded-For / X-Real-IP 请求头。
 */
@Component
public class ClientIpResolver {

    private static final Set<String> DEFAULT_TRUSTED_PROXIES = Set.of(
            "127.0.0.1",
            "0:0:0:0:0:0:0:1",
            "::1"
    );

    private final Set<String> trustedProxies;

    public ClientIpResolver(@Value("${game-next.security.trusted-proxies:}") String configuredProxies) {
        Set<String> merged = new HashSet<>(DEFAULT_TRUSTED_PROXIES);
        if (StringUtils.hasText(configuredProxies)) {
            Arrays.stream(configuredProxies.split(","))
                    .map(String::trim)
                    .filter(StringUtils::hasText)
                    .forEach(merged::add);
        }
        this.trustedProxies = Collections.unmodifiableSet(merged);
    }

    public String resolve(HttpServletRequest request) {
        if (request == null) {
            return "";
        }
        String remoteAddr = request.getRemoteAddr() != null ? request.getRemoteAddr().trim() : "";
        if (!trustedProxies.contains(remoteAddr)) {
            return remoteAddr;
        }
        String xff = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(xff)) {
            for (String part : xff.split(",")) {
                String candidate = part.trim();
                if (StringUtils.hasText(candidate) && !"unknown".equalsIgnoreCase(candidate)) {
                    return candidate;
                }
            }
        }
        String realIp = request.getHeader("X-Real-IP");
        if (StringUtils.hasText(realIp) && !"unknown".equalsIgnoreCase(realIp.trim())) {
            return realIp.trim();
        }
        return remoteAddr;
    }
}
