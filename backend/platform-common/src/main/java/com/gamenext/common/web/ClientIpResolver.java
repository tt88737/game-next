package com.gamenext.common.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 可信代理客户端真实 IP 解析器。
 * 仅当直连 remoteAddr 属于受信任代理时才采信 X-Real-IP / X-Forwarded-For 请求头；
 * 解析 X-Forwarded-For 时从右向左跳过受信任代理，取首个非受信任客户端 IP，防止客户端伪造最左段绕过限频。
 */
@Component
public class ClientIpResolver {

    private static final Set<String> DEFAULT_TRUSTED_PROXIES = Set.of(
            "127.0.0.1",
            "0:0:0:0:0:0:0:1",
            "::1"
    );
    private static final Pattern IP_LITERAL_PATTERN = Pattern.compile("^[0-9a-fA-F:.]{2,64}$");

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
        // 1. 优先采信由反向代理覆写的 X-Real-IP
        String realIp = request.getHeader("X-Real-IP");
        if (isValidIpLiteral(realIp)) {
            return realIp.trim();
        }
        // 2. X-Forwarded-For 从右向左跳过受信任代理，取首个非受信任节点
        String xff = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(xff)) {
            String[] parts = xff.split(",");
            for (int i = parts.length - 1; i >= 0; i--) {
                String candidate = parts[i].trim();
                if (!isValidIpLiteral(candidate)) {
                    continue;
                }
                if (!trustedProxies.contains(candidate)) {
                    return candidate;
                }
            }
        }
        return remoteAddr;
    }

    private boolean isValidIpLiteral(String raw) {
        if (!StringUtils.hasText(raw)) {
            return false;
        }
        String trimmed = raw.trim();
        if ("unknown".equalsIgnoreCase(trimmed)) {
            return false;
        }
        return IP_LITERAL_PATTERN.matcher(trimmed).matches();
    }
}
