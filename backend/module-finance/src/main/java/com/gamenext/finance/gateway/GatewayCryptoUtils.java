package com.gamenext.finance.gateway;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 支付网关加解密、签名校验、IP 白名单与配置脱敏工具。
 */
public final class GatewayCryptoUtils {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "secret", "apisecret", "appsecret", "signkey", "apikey",
            "privatekey", "password", "token", "webhooksecret", "payoutsecret"
    );

    private GatewayCryptoUtils() {
    }

    public static String hmacSha256Hex(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(raw.length * 2);
            for (byte b : raw) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception ex) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "HMAC-SHA256 计算失败");
        }
    }

    public static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return MessageDigest.isEqual(
                a.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8),
                b.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)
        );
    }

    public static Map<String, Object> parseJsonMap(String json) {
        if (!StringUtils.hasText(json)) {
            return Collections.emptyMap();
        }
        try {
            return MAPPER.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return Collections.emptyMap();
        }
    }

    public static String extractSecret(Map<String, Object> config, String defaultSecret) {
        for (String key : new String[]{"secret", "apiSecret", "signKey", "appSecret", "webhookSecret"}) {
            Object val = config.get(key);
            if (val != null && StringUtils.hasText(val.toString())) {
                return val.toString().trim();
            }
        }
        return defaultSecret;
    }

    public static String maskConfigJson(String configJson) {
        if (!StringUtils.hasText(configJson)) {
            return "";
        }
        try {
            Map<String, Object> map = MAPPER.readValue(configJson, new TypeReference<>() {});
            Map<String, Object> masked = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : map.entrySet()) {
                String k = entry.getKey();
                Object v = entry.getValue();
                if (v != null && isSensitiveKey(k)) {
                    masked.put(k, maskSecretValue(v.toString()));
                } else {
                    masked.put(k, v);
                }
            }
            return MAPPER.writeValueAsString(masked);
        } catch (Exception ex) {
            return "****";
        }
    }

    public static String mergeConfigJson(String existingJson, String incomingJson) {
        if (!StringUtils.hasText(incomingJson)) {
            return existingJson == null ? "" : existingJson;
        }
        Map<String, Object> existingMap = parseJsonMap(existingJson);
        try {
            Map<String, Object> incomingMap = MAPPER.readValue(incomingJson, new TypeReference<>() {});
            Map<String, Object> merged = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : incomingMap.entrySet()) {
                String k = entry.getKey();
                Object v = entry.getValue();
                if (v != null && isSensitiveKey(k) && v.toString().contains("****") && existingMap.containsKey(k)) {
                    merged.put(k, existingMap.get(k));
                } else {
                    merged.put(k, v);
                }
            }
            return MAPPER.writeValueAsString(merged);
        } catch (Exception ex) {
            return incomingJson.trim();
        }
    }

    public static boolean isIpAllowed(String ipWhitelist, String clientIp) {
        if (!StringUtils.hasText(ipWhitelist)) {
            return true;
        }
        if (!StringUtils.hasText(clientIp)) {
            return false;
        }
        String normalized = normalizeLocalIp(clientIp.trim());
        for (String item : ipWhitelist.split(",")) {
            String allowed = normalizeLocalIp(item.trim());
            if ("*".equals(allowed) || allowed.equalsIgnoreCase(normalized)) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeLocalIp(String ip) {
        return "0:0:0:0:0:0:0:1".equals(ip) || "::1".equals(ip) ? "127.0.0.1" : ip;
    }

    private static boolean isSensitiveKey(String key) {
        if (key == null) {
            return false;
        }
        String lower = key.toLowerCase(Locale.ROOT);
        return SENSITIVE_KEYS.contains(lower) || lower.contains("secret") || lower.contains("key") || lower.contains("token");
    }

    private static String maskSecretValue(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.length() <= 4) {
            return "****";
        }
        return "****" + trimmed.substring(trimmed.length() - 4);
    }
}
