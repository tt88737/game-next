package com.gamenext.common.security;

import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import org.springframework.util.StringUtils;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.util.Locale;

/**
 * 统一公网 URL SSRF 防护校验器（用于 S3/R2/OSS 对象存储端点与 CDN 域名）
 */
public final class PublicUrlGuard {

    private PublicUrlGuard() {
    }

    public static void assertSafePublicHttpsUrl(String raw, String label) {
        if (!StringUtils.hasText(raw)) {
            throw new BizException(ErrorCode.PARAM_ERROR, label + "不能为空");
        }
        String trimmed = raw.trim();
        if (trimmed.length() > 512 || trimmed.contains("\\")
                || trimmed.chars().anyMatch(ch -> ch < 0x20 || ch == 0x7F)) {
            throw new BizException(ErrorCode.PARAM_ERROR, label + "包含非法字符或超长");
        }
        URI uri;
        try {
            uri = URI.create(trimmed);
        } catch (Exception ex) {
            throw new BizException(ErrorCode.PARAM_ERROR, label + " URL 格式非法");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"https".equals(scheme)) {
            throw new BizException(ErrorCode.PARAM_ERROR, label + "仅允许使用安全的 https:// 协议");
        }
        if (uri.getUserInfo() != null) {
            throw new BizException(ErrorCode.PARAM_ERROR, label + "不允许包含内嵌认证信息");
        }
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (host.startsWith("[") && host.endsWith("]")) {
            host = host.substring(1, host.length() - 1);
        }
        if (!StringUtils.hasText(host) || "localhost".equals(host) || host.endsWith(".local")
                || host.endsWith(".internal") || isNonStandardIpv4Literal(host)) {
            throw new BizException(ErrorCode.PARAM_ERROR, label + "不允许指向本机或非标准 IP 地址");
        }

        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(host);
        } catch (Exception ex) {
            throw new BizException(ErrorCode.PARAM_ERROR, label + "域名解析失败（安全策略 Fail-Closed）");
        }
        if (addresses == null || addresses.length == 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, label + "域名无有效解析记录");
        }
        for (InetAddress addr : addresses) {
            if (isForbiddenAddress(addr)) {
                throw new BizException(ErrorCode.PARAM_ERROR, label + "不允许指向本机/内网/保留 IP 地址");
            }
        }
    }

    private static boolean isNonStandardIpv4Literal(String host) {
        // 拒绝纯数字（十进制 IP 如 2130706433）、0x 十六进制或简写八进制 IP
        if (host.matches("^\\d+$") || host.matches("^0x[0-9a-f]+$")) {
            return true;
        }
        if (host.matches("^[0-9.xXa-fA-F]+$")) {
            String[] parts = host.split("\\.");
            if (parts.length != 4) {
                return true;
            }
            for (String p : parts) {
                if (p.isEmpty() || p.toLowerCase(Locale.ROOT).startsWith("0x") || (p.length() > 1 && p.startsWith("0"))) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean isForbiddenAddress(InetAddress addr) {
        if (addr.isAnyLocalAddress() || addr.isLoopbackAddress()
                || addr.isLinkLocalAddress() || addr.isSiteLocalAddress()
                || addr.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = addr.getAddress();
        if (addr instanceof Inet4Address && bytes.length == 4) {
            return isForbiddenIpv4Bytes(bytes);
        }
        if (addr instanceof Inet6Address && bytes.length == 16) {
            // IPv6 ULA: fc00::/7, Link-local: fe80::/10
            int b0 = bytes[0] & 0xFF;
            int b1 = bytes[1] & 0xFF;
            if ((b0 & 0xFE) == 0xFC) return true;
            if (b0 == 0xFE && (b1 & 0xC0) == 0x80) return true;
            // IPv4-mapped IPv6: ::ffff:a.b.c.d
            boolean isV4Mapped = true;
            for (int i = 0; i < 10; i++) {
                if (bytes[i] != 0) {
                    isV4Mapped = false;
                    break;
                }
            }
            if (isV4Mapped && (bytes[10] & 0xFF) == 0xFF && (bytes[11] & 0xFF) == 0xFF) {
                return isForbiddenIpv4Bytes(new byte[]{bytes[12], bytes[13], bytes[14], bytes[15]});
            }
        }
        return false;
    }

    private static boolean isForbiddenIpv4Bytes(byte[] b) {
        int a = b[0] & 0xFF;
        int c = b[1] & 0xFF;
        if (a == 0 || a == 10 || a == 127) return true;
        if (a == 100 && c >= 64 && c <= 127) return true; // CGNAT 100.64.0.0/10
        if (a == 169 && c == 254) return true; // Link-local / cloud metadata
        if (a == 172 && c >= 16 && c <= 31) return true;
        if (a == 192 && c == 168) return true;
        if (a >= 224) return true; // Multicast / reserved
        return false;
    }
}
