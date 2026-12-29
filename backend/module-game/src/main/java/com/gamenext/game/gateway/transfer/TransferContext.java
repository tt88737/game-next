package com.gamenext.game.gateway.transfer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.http.ProxySpec;
import com.gamenext.game.entity.GameProvider;
import lombok.Builder;
import lombok.Getter;
import org.springframework.util.StringUtils;

import java.util.Locale;

/**
 * Transfer 适配器统一执行上下文（零硬编码密钥，全部从 GameProvider 与 extConfig 读取）。
 */
@Getter
@Builder
public class TransferContext {

    private final GameProvider provider;
    private final JsonNode extConfig;
    private final String memberPrefix;
    private final boolean dryRun;
    private final ProxySpec proxySpec;

    public static TransferContext from(GameProvider provider, ObjectMapper objectMapper) {
        if (provider == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "三方厂商不存在");
        }
        JsonNode ext = parseExtConfig(provider.getExtConfig(), objectMapper);
        String prefix = readString(ext, "memberPrefix", "");
        boolean dryRun = readBoolean(ext, "dryRun", false);
        ProxySpec proxy = parseProxy(ext);
        return TransferContext.builder()
                .provider(provider)
                .extConfig(ext)
                .memberPrefix(prefix)
                .dryRun(dryRun)
                .proxySpec(proxy)
                .build();
    }

    public String providerCode() {
        return provider == null || provider.getProviderCode() == null
                ? ""
                : provider.getProviderCode().trim().toUpperCase(Locale.ROOT);
    }

    public String apiGateway() {
        return trimSlash(provider == null ? null : provider.getApiGateway());
    }

    public String gameUrl() {
        String custom = extStringFirst("gameUrl", "gameGateway");
        return StringUtils.hasText(custom) ? trimSlash(custom) : apiGateway();
    }

    public String recordUrl() {
        String custom = extStringFirst("recordUrl", "reportUrl", "orderUrl");
        return StringUtils.hasText(custom) ? trimSlash(custom) : apiGateway();
    }

    public String merchantCode() {
        return safeTrim(provider == null ? null : provider.getMerchantCode());
    }

    public String appId() {
        return safeTrim(provider == null ? null : provider.getAppId());
    }

    public String apiSecret() {
        return safeTrim(provider == null ? null : provider.getApiSecretEnc());
    }

    public String callbackSecret() {
        return safeTrim(provider == null ? null : provider.getCallbackSecretEnc());
    }

    public String currency() {
        String cur = provider == null ? null : provider.getCurrency();
        return StringUtils.hasText(cur) ? cur.trim().toUpperCase(Locale.ROOT) : "BRL";
    }

    public String lang() {
        String l = provider == null ? null : provider.getLang();
        return StringUtils.hasText(l) ? l.trim() : "en";
    }

    public String extString(String key) {
        return extString(key, "");
    }

    public String extString(String key, String defaultVal) {
        return readString(extConfig, key, defaultVal);
    }

    public String extStringFirst(String... keys) {
        if (extConfig == null || !extConfig.isObject() || keys == null) {
            return "";
        }
        for (String key : keys) {
            String val = readString(extConfig, key, "");
            if (StringUtils.hasText(val)) {
                return val;
            }
        }
        return "";
    }

    public int extInt(String key, int defaultVal) {
        if (extConfig == null || !extConfig.hasNonNull(key)) {
            return defaultVal;
        }
        JsonNode node = extConfig.get(key);
        if (node.isNumber()) {
            return node.asInt();
        }
        try {
            return Integer.parseInt(node.asText().trim());
        } catch (NumberFormatException ignored) {
            return defaultVal;
        }
    }

    public boolean extBoolean(String key, boolean defaultVal) {
        return readBoolean(extConfig, key, defaultVal);
    }

    public String resolvePlayerId(Long userId) {
        if (userId == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "userId 不能为空");
        }
        String prefix = memberPrefix == null ? "" : memberPrefix.trim();
        return prefix + userId;
    }

    public Long extractUserId(String playerId) {
        if (!StringUtils.hasText(playerId)) {
            return null;
        }
        String raw = playerId.trim();
        String prefix = memberPrefix == null ? "" : memberPrefix.trim();
        if (StringUtils.hasText(prefix)) {
            if (!raw.startsWith(prefix)) {
                return null;
            }
            raw = raw.substring(prefix.length());
        }
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public String requireApiGateway() {
        String gw = apiGateway();
        if (!StringUtils.hasText(gw)) {
            throw new BizException(ErrorCode.BIZ_ERROR, providerCode() + " 未配置 API 网关地址");
        }
        return gw;
    }

    public String requireConfig(String value, String fieldName) {
        if (!StringUtils.hasText(value)) {
            throw new BizException(ErrorCode.BIZ_ERROR, providerCode() + " 缺少必填配置: " + fieldName);
        }
        return value.trim();
    }

    private static JsonNode parseExtConfig(String raw, ObjectMapper objectMapper) {
        if (!StringUtils.hasText(raw)) {
            return MissingNode.getInstance();
        }
        try {
            JsonNode node = objectMapper.readTree(raw.trim());
            return node != null ? node : MissingNode.getInstance();
        } catch (Exception ignored) {
            return MissingNode.getInstance();
        }
    }

    private static ProxySpec parseProxy(JsonNode ext) {
        if (ext == null || !ext.isObject() || !ext.hasNonNull("proxy")) {
            return null;
        }
        JsonNode proxyNode = ext.get("proxy");
        if (proxyNode.isObject()) {
            String host = readString(proxyNode, "host", "");
            int port = proxyNode.hasNonNull("port") ? proxyNode.get("port").asInt(0) : 0;
            String username = readString(proxyNode, "username", "");
            String password = readString(proxyNode, "password", "");
            ProxySpec spec = new ProxySpec(host, port, username, password);
            return spec.isValid() ? spec : null;
        }
        if (proxyNode.isTextual()) {
            String raw = proxyNode.asText().trim();
            if (!StringUtils.hasText(raw)) {
                return null;
            }
            // 支持 http://user:pass@host:port 或 host:port 或 host:port:user:pass
            String cleaned = raw.replaceFirst("(?i)^https?://", "");
            String username = "";
            String password = "";
            String hostPort = cleaned;
            if (cleaned.contains("@")) {
                int atIdx = cleaned.lastIndexOf('@');
                String auth = cleaned.substring(0, atIdx);
                hostPort = cleaned.substring(atIdx + 1);
                String[] authParts = auth.split(":", 2);
                username = authParts[0];
                password = authParts.length > 1 ? authParts[1] : "";
            }
            String[] parts = hostPort.split(":");
            if (parts.length == 2) {
                try {
                    ProxySpec spec = new ProxySpec(parts[0].trim(), Integer.parseInt(parts[1].trim()), username, password);
                    return spec.isValid() ? spec : null;
                } catch (NumberFormatException ignored) {
                    return null;
                }
            } else if (parts.length >= 4 && !StringUtils.hasText(username)) {
                try {
                    ProxySpec spec = new ProxySpec(parts[0].trim(), Integer.parseInt(parts[1].trim()), parts[2], parts[3]);
                    return spec.isValid() ? spec : null;
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    private static String readString(JsonNode node, String key, String defaultVal) {
        if (node == null || !node.isObject() || !node.hasNonNull(key)) {
            return defaultVal;
        }
        String text = node.get(key).asText();
        return StringUtils.hasText(text) ? text.trim() : defaultVal;
    }

    private static boolean readBoolean(JsonNode node, String key, boolean defaultVal) {
        if (node == null || !node.isObject() || !node.hasNonNull(key)) {
            return defaultVal;
        }
        JsonNode child = node.get(key);
        if (child.isBoolean()) {
            return child.asBoolean();
        }
        if (child.isNumber()) {
            return child.asInt() != 0;
        }
        String text = child.asText().trim().toLowerCase(Locale.ROOT);
        if ("true".equals(text) || "1".equals(text) || "yes".equals(text)) {
            return true;
        }
        if ("false".equals(text) || "0".equals(text) || "no".equals(text)) {
            return false;
        }
        return defaultVal;
    }

    private static String trimSlash(String url) {
        if (!StringUtils.hasText(url)) {
            return "";
        }
        return url.trim().replaceAll("/+$", "");
    }

    private static String safeTrim(String val) {
        return val == null ? "" : val.trim();
    }
}
