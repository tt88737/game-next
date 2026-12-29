package com.gamenext.game.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.game.dto.ThirdLaunchVO;
import com.gamenext.game.entity.GameProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;

/**
 * 标准 Seamless 无缝钱包三方厂商适配器。
 */
@Component
@RequiredArgsConstructor
public class StandardSeamlessProviderAdapter implements ThirdGameProviderAdapter {

    public static final String ADAPTER_CODE = "STANDARD_SEAMLESS";
    private static final long MAX_TIMESTAMP_DRIFT_SECONDS = 300L;

    private final ObjectMapper objectMapper;

    @Value("${game-next.game.seamless.allow-empty-callback-secret:false}")
    private boolean allowEmptyCallbackSecret;

    @Override
    public String providerCode() {
        return ADAPTER_CODE;
    }

    @Override
    public String walletMode() {
        return GameProvider.WALLET_SEAMLESS;
    }

    @Override
    public ThirdLaunchVO launchGame(ThirdLaunchContext ctx) {
        GameProvider provider = ctx.getProvider();
        String gateway = StringUtils.hasText(provider.getApiGateway())
                ? provider.getApiGateway().trim().replaceAll("/+$", "")
                : "https://sandbox.game-gateway.local";
        String externalGameId = StringUtils.hasText(ctx.getCatalog().getExternalGameId())
                ? ctx.getCatalog().getExternalGameId().trim()
                : ctx.getCatalog().getGameCode();
        String currency = StringUtils.hasText(provider.getCurrency()) ? provider.getCurrency() : "BRL";
        String lang = StringUtils.hasText(provider.getLang()) ? provider.getLang() : "en";
        String appId = StringUtils.hasText(provider.getAppId()) ? provider.getAppId() : provider.getMerchantCode();
        long ts = Instant.now().getEpochSecond();

        String rawToSign = (appId == null ? "" : appId) + "|" + externalGameId + "|" + ctx.getSessionId() + "|" + ts;
        String sign = StringUtils.hasText(provider.getApiSecretEnc())
                ? hmacSha256Hex(provider.getApiSecretEnc(), rawToSign)
                : "";

        StringBuilder url = new StringBuilder(gateway)
                .append("/launch?appId=").append(encode(appId))
                .append("&gameId=").append(encode(externalGameId))
                .append("&sessionId=").append(encode(ctx.getSessionId()))
                .append("&mode=").append(encode(ctx.getMode()))
                .append("&device=").append(encode(ctx.getDevice()))
                .append("&currency=").append(encode(currency))
                .append("&lang=").append(encode(lang))
                .append("&ts=").append(ts);
        if (StringUtils.hasText(ctx.getReturnUrl())) {
            url.append("&returnUrl=").append(encode(ctx.getReturnUrl().trim()));
        }
        if (StringUtils.hasText(sign)) {
            url.append("&sign=").append(sign);
        }

        ThirdLaunchVO vo = new ThirdLaunchVO();
        vo.setSessionId(ctx.getSessionId());
        vo.setGameCode(ctx.getCatalog().getGameCode());
        vo.setProviderCode(provider.getProviderCode());
        vo.setWalletMode(walletMode());
        vo.setMode(ctx.getMode());
        vo.setLaunchUrl(url.toString());
        vo.setSim(false);
        return vo;
    }

    @Override
    public ThirdCallbackCommand verifyAndParseCallback(ThirdCallbackContext ctx) {
        GameProvider provider = ctx.getProvider();
        verifyIpWhitelist(provider.getIpWhitelist(), ctx.getClientIp());

        JsonNode root;
        try {
            root = objectMapper.readTree(ctx.getRawBody());
        } catch (Exception ex) {
            throw new BizException(ErrorCode.PARAM_ERROR, "回调报文不是合法 JSON");
        }
        if (root == null || !root.isObject()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "回调报文格式错误");
        }

        verifySignatureAndTimestamp(provider.getCallbackSecretEnc(), ctx.getHeaders(), ctx.getRawBody(), root);

        ThirdCallbackCommand cmd = new ThirdCallbackCommand();
        cmd.setAction(ctx.getAction().trim().toLowerCase());
        cmd.setExternalTxId(firstText(root, "externalTxId", "txId", "transactionId"));
        cmd.setExternalRoundId(firstText(root, "externalRoundId", "roundId"));
        cmd.setRoundOrderNo(firstText(root, "roundOrderNo", "roundId", "externalRoundId"));
        cmd.setSessionId(firstText(root, "sessionId"));
        if (root.hasNonNull("userId") && root.get("userId").canConvertToLong()) {
            cmd.setUserId(root.get("userId").asLong());
        }
        cmd.setGameCode(firstText(root, "gameCode", "gameId"));
        cmd.setAmount(firstDecimal(root, "amount"));
        cmd.setBetAmount(firstDecimal(root, "betAmount"));
        cmd.setWinAmount(firstDecimal(root, "winAmount"));
        cmd.setValidBetAmount(firstDecimal(root, "validBetAmount"));
        cmd.setCurrency(firstText(root, "currency"));
        return cmd;
    }

    private void verifyIpWhitelist(String whitelist, String clientIp) {
        if (!StringUtils.hasText(whitelist)) {
            return;
        }
        String trimmed = whitelist.trim();
        if ("*".equals(trimmed)) {
            return;
        }
        boolean allowed = Arrays.stream(trimmed.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .anyMatch(ip -> ip.equals(clientIp));
        if (!allowed) {
            throw new BizException(ErrorCode.FORBIDDEN, "回调IP不在白名单内: " + clientIp);
        }
    }

    private void verifySignatureAndTimestamp(String secret, Map<String, String> headers, String rawBody, JsonNode root) {
        if (!StringUtils.hasText(secret)) {
            if (allowEmptyCallbackSecret) {
                return;
            }
            throw new BizException(ErrorCode.UNAUTHORIZED, "未配置回调签名密钥，拒绝无签名回调");
        }
        String tsStr = headerIgnoreCase(headers, "X-Timestamp");
        if (!StringUtils.hasText(tsStr)) {
            tsStr = firstText(root, "timestamp", "ts");
        }
        if (!StringUtils.hasText(tsStr)) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "缺少回调时间戳");
        }
        long ts;
        try {
            ts = Long.parseLong(tsStr.trim());
        } catch (NumberFormatException ex) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "回调时间戳格式错误");
        }
        long tsSeconds = ts > 9_999_999_999L ? ts / 1000L : ts;
        long nowSeconds = Instant.now().getEpochSecond();
        if (Math.abs(nowSeconds - tsSeconds) > MAX_TIMESTAMP_DRIFT_SECONDS) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "回调时间戳已过期");
        }

        String signature = headerIgnoreCase(headers, "X-Signature");
        if (!StringUtils.hasText(signature)) {
            signature = firstText(root, "sign", "signature");
        }
        if (!StringUtils.hasText(signature)) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "缺少回调签名");
        }

        String payload = tsStr.trim() + "." + (rawBody == null ? "" : rawBody);
        String expectedHex = hmacSha256Hex(secret, payload);
        String expectedB64 = hmacSha256Base64(secret, payload);
        byte[] actualBytes = signature.trim().getBytes(StandardCharsets.UTF_8);
        boolean matched = MessageDigest.isEqual(actualBytes, expectedHex.getBytes(StandardCharsets.UTF_8))
                || MessageDigest.isEqual(actualBytes, expectedB64.getBytes(StandardCharsets.UTF_8));
        if (!matched) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "回调验签失败");
        }
    }

    private String headerIgnoreCase(Map<String, String> headers, String name) {
        if (headers == null || headers.isEmpty()) {
            return null;
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private String firstText(JsonNode root, String... keys) {
        for (String key : keys) {
            JsonNode node = root.get(key);
            if (node != null && !node.isNull()) {
                String text = node.asText();
                if (StringUtils.hasText(text)) {
                    return text.trim();
                }
            }
        }
        return null;
    }

    private BigDecimal firstDecimal(JsonNode root, String... keys) {
        for (String key : keys) {
            JsonNode node = root.get(key);
            if (node != null && !node.isNull() && StringUtils.hasText(node.asText())) {
                try {
                    return new BigDecimal(node.asText().trim());
                } catch (NumberFormatException ignored) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "金额字段格式错误: " + key);
                }
            }
        }
        return null;
    }

    public static String hmacSha256Hex(String secret, String data) {
        return HexFormat.of().formatHex(hmacSha256(secret, data));
    }

    public static String hmacSha256Base64(String secret, String data) {
        return Base64.getEncoder().encodeToString(hmacSha256(secret, data));
    }

    private static byte[] hmacSha256(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC-SHA256 计算失败", ex);
        }
    }

    private String encode(String val) {
        return URLEncoder.encode(val == null ? "" : val, StandardCharsets.UTF_8);
    }
}
