package com.gamenext.game.gateway.transfer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.http.ProxySpec;
import com.gamenext.common.http.ThirdHttpClient;
import com.gamenext.common.http.ThirdHttpResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Transfer 适配器公共抽象基类：集中封装参数校验、代理读取、加密签名、XML/JSON 解析与 dryRun 安全兜底。
 */
@Slf4j
public abstract class AbstractTransferGameAdapter implements TransferGameAdapter {

    protected final ThirdHttpClient httpClient;
    protected final ObjectMapper objectMapper;

    protected AbstractTransferGameAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
    }

    protected String resolvePlayerId(TransferContext ctx, Long userId) {
        return ctx.resolvePlayerId(userId);
    }

    protected ProxySpec parseProxy(TransferContext ctx) {
        return ctx == null ? null : ctx.getProxySpec();
    }

    protected boolean isDryRun(TransferContext ctx) {
        return ctx != null && ctx.isDryRun();
    }

    protected String requireConfig(TransferContext ctx, String value, String fieldName) {
        return ctx.requireConfig(value, fieldName);
    }

    protected String trimTrailingSlash(String url) {
        if (!StringUtils.hasText(url)) {
            return "";
        }
        return url.trim().replaceAll("/+$", "");
    }

    protected String encodeUrl(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    protected String buildQueryString(Map<String, ?> params) {
        if (params == null || params.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, ?> entry : params.entrySet()) {
            if (!StringUtils.hasText(entry.getKey()) || entry.getValue() == null) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append('&');
            }
            sb.append(entry.getKey()).append('=').append(entry.getValue());
        }
        return sb.toString();
    }

    protected String buildEncodedQueryString(Map<String, ?> params) {
        if (params == null || params.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, ?> entry : params.entrySet()) {
            if (!StringUtils.hasText(entry.getKey()) || entry.getValue() == null) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append('&');
            }
            sb.append(encodeUrl(entry.getKey())).append('=').append(encodeUrl(String.valueOf(entry.getValue())));
        }
        return sb.toString();
    }

    protected JsonNode parseJson(String body) {
        if (!StringUtils.hasText(body)) {
            return null;
        }
        try {
            return objectMapper.readTree(body);
        } catch (Exception ex) {
            log.warn("[{}] 响应 JSON 解析失败: {}", providerCode(), ex.getMessage());
            return null;
        }
    }

    protected String parseXmlTag(String xml, String tagName) {
        if (!StringUtils.hasText(xml) || !StringUtils.hasText(tagName)) {
            return null;
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setExpandEntityReferences(false);
            Document doc = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
            NodeList nodes = doc.getElementsByTagName(tagName);
            if (nodes.getLength() == 0) {
                return null;
            }
            String text = nodes.item(0).getTextContent();
            return text == null ? null : text.trim();
        } catch (Exception ex) {
            log.warn("[{}] 响应 XML 解析失败(tag={}): {}", providerCode(), tagName, ex.getMessage());
            return null;
        }
    }

    protected String toJsonQuietly(Object obj) {
        if (obj == null) {
            return "";
        }
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ignored) {
            return String.valueOf(obj);
        }
    }

    protected String normalizeGameCode(String externalGameId) {
        String ext = StringUtils.hasText(externalGameId) ? externalGameId.trim().toUpperCase(Locale.ROOT) : "UNKNOWN";
        String prefix = providerCode() + "_";
        return ext.startsWith(prefix) ? ext : prefix + ext;
    }

    protected String stripProviderPrefix(String gameCode) {
        if (!StringUtils.hasText(gameCode)) {
            return "";
        }
        String trimmed = gameCode.trim();
        String prefix = providerCode() + "_";
        if (trimmed.toUpperCase(Locale.ROOT).startsWith(prefix)) {
            return trimmed.substring(prefix.length());
        }
        return trimmed;
    }

    protected ThirdGameCatalogItem buildCatalogItem(String externalGameId,
                                                    String gameName,
                                                    String categoryCode,
                                                    String coverUrl) {
        return ThirdGameCatalogItem.builder()
                .externalGameId(externalGameId)
                .gameCode(normalizeGameCode(externalGameId))
                .gameName(StringUtils.hasText(gameName) ? gameName.trim() : externalGameId)
                .categoryCode(StringUtils.hasText(categoryCode) ? categoryCode.trim().toUpperCase(Locale.ROOT) : "SLOT")
                .coverUrl(coverUrl == null ? "" : coverUrl.trim())
                .supportDemo(1)
                .deviceType("ALL")
                .status(1)
                .build();
    }

    protected BigDecimal resolveBalanceDecimal(JsonNode node, String... path) {
        JsonNode cur = node;
        for (String p : path) {
            if (cur == null) {
                return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
            }
            cur = cur.get(p);
        }
        if (cur == null || cur.isNull() || !StringUtils.hasText(cur.asText())) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        try {
            return new BigDecimal(cur.asText().trim()).setScale(4, RoundingMode.HALF_UP);
        } catch (NumberFormatException ignored) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
    }

    protected LocalDateTime parseEpochOrIso(JsonNode node, LocalDateTime fallback) {
        if (node == null || node.isNull()) {
            return fallback;
        }
        if (node.isNumber()) {
            long val = node.asLong();
            long epochMs = val > 9_999_999_999L ? val : val * 1000L;
            return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMs), ZoneOffset.UTC);
        }
        String text = node.asText().trim();
        if (!StringUtils.hasText(text)) {
            return fallback;
        }
        try {
            return Instant.parse(text).atZone(ZoneOffset.UTC).toLocalDateTime();
        } catch (Exception ignored) {
            try {
                return LocalDateTime.parse(text);
            } catch (Exception ignored2) {
                return fallback;
            }
        }
    }

    protected String textOrDefault(JsonNode node, String field, String defaultVal) {
        if (node == null || !node.hasNonNull(field)) {
            return defaultVal;
        }
        String val = node.get(field).asText();
        return StringUtils.hasText(val) ? val.trim() : defaultVal;
    }

    protected BigDecimal decimalOrZero(JsonNode node, String field) {
        if (node == null || !node.hasNonNull(field)) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        try {
            return new BigDecimal(node.get(field).asText().trim()).setScale(4, RoundingMode.HALF_UP);
        } catch (Exception ignored) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
    }

    // ==================== dryRun 安全兜底 ====================

    protected BigDecimal dryRunBalance(TransferContext ctx) {
        String configured = ctx == null ? "" : ctx.extString("dryRunBalance", "");
        if (StringUtils.hasText(configured)) {
            try {
                return new BigDecimal(configured).setScale(4, RoundingMode.HALF_UP);
            } catch (NumberFormatException ignored) {
                // fallback to zero
            }
        }
        return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
    }

    protected TransferResult dryRunTransfer(String orderNo, BigDecimal amount, String direction) {
        String extTxId = "DRY_" + providerCode() + "_" + direction + "_" + orderNo;
        return TransferResult.ok(orderNo, extTxId, amount, "dryRun 模拟" + direction + "成功", "{\"dryRun\":true}");
    }

    protected String dryRunLaunchUrl(TransferContext ctx, Long userId, String gameCode, String mode, String device) {
        String base = StringUtils.hasText(ctx.apiGateway()) ? ctx.apiGateway() : "https://dryrun.game-gateway.local";
        return base + "/dryrun/" + providerCode().toLowerCase(Locale.ROOT)
                + "?player=" + encodeUrl(resolvePlayerId(ctx, userId))
                + "&game=" + encodeUrl(gameCode)
                + "&mode=" + encodeUrl(StringUtils.hasText(mode) ? mode : "REAL")
                + "&device=" + encodeUrl(StringUtils.hasText(device) ? device : "H5")
                + "&lang=" + encodeUrl(ctx.lang());
    }

    /**
     * dryRun 模式下若 extConfig 配置了 dryRunOrders 数组，则解析返回用于联调/验收；否则返回空列表。
     */
    protected List<ThirdGameOrderItem> dryRunOrders(TransferContext ctx, LocalDateTime end) {
        List<ThirdGameOrderItem> list = new ArrayList<>();
        if (ctx == null || ctx.getExtConfig() == null || !ctx.getExtConfig().has("dryRunOrders")) {
            return list;
        }
        JsonNode ordersNode = ctx.getExtConfig().get("dryRunOrders");
        if (!ordersNode.isArray()) {
            return list;
        }
        LocalDateTime now = end != null ? end : LocalDateTime.now(ZoneOffset.UTC);
        for (JsonNode n : ordersNode) {
            if (n == null || !n.isObject()) {
                continue;
            }
            String roundOrderNo = textOrDefault(n, "roundOrderNo", "");
            if (!StringUtils.hasText(roundOrderNo)) {
                continue;
            }
            Long userId = n.hasNonNull("userId") ? n.get("userId").asLong() : ctx.extractUserId(textOrDefault(n, "playerId", ""));
            if (userId == null) {
                continue;
            }
            BigDecimal bet = decimalOrZero(n, "betAmount").abs();
            BigDecimal win = decimalOrZero(n, "winAmount").max(BigDecimal.ZERO);
            BigDecimal validBet = n.hasNonNull("validBetAmount") ? decimalOrZero(n, "validBetAmount").abs() : bet;
            String gameCode = normalizeGameCode(textOrDefault(n, "gameCode", "DEMO_GAME"));
            list.add(ThirdGameOrderItem.builder()
                    .roundOrderNo(roundOrderNo)
                    .externalRoundId(textOrDefault(n, "externalRoundId", roundOrderNo))
                    .externalTxId(textOrDefault(n, "externalTxId", roundOrderNo))
                    .userId(userId)
                    .gameCode(gameCode)
                    .betAmount(bet)
                    .validBetAmount(validBet)
                    .winAmount(win)
                    .outcome(win.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE")
                    .currency(textOrDefault(n, "currency", ctx.currency()))
                    .betTime(parseEpochOrIso(n.get("betTime"), now))
                    .settleTime(parseEpochOrIso(n.get("settleTime"), now))
                    .rawPayload(n.toString())
                    .build());
        }
        return list;
    }

    @Override
    public TransferConnectionResult testConnection(TransferContext ctx) {
        long startNs = System.nanoTime();
        if (isDryRun(ctx)) {
            long latencyMs = (System.nanoTime() - startNs) / 1_000_000L;
            return TransferConnectionResult.success(providerCode(), latencyMs, "dryRun 模式模拟连通成功");
        }
        String gateway = ctx == null ? "" : ctx.apiGateway();
        if (!StringUtils.hasText(gateway)) {
            return TransferConnectionResult.failure(providerCode(), 0L, "未配置 API 网关地址");
        }
        ThirdHttpResponse resp = httpClient.get(gateway, Map.of(), parseProxy(ctx));
        if (resp.error() == null && resp.statusCode() > 0 && resp.statusCode() < 500) {
            return TransferConnectionResult.success(providerCode(), resp.latencyMs(), "HTTP " + resp.statusCode() + " 网关可达");
        }
        String reason = resp.error() != null ? resp.error() : "HTTP " + resp.statusCode();
        return TransferConnectionResult.failure(providerCode(), resp.latencyMs(), reason);
    }

    // ==================== 公共摘要与加密工具 ====================

    public static String md5Hex(String input) {
        return digestHex("MD5", input);
    }

    public static String sha256Hex(String input) {
        return digestHex("SHA-256", input);
    }

    private static String digestHex(String algorithm, String input) {
        try {
            MessageDigest md = MessageDigest.getInstance(algorithm);
            byte[] digest = md.digest((input == null ? "" : input).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException(algorithm + " 计算失败", ex);
        }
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
            return mac.doFinal((data == null ? "" : data).getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC-SHA256 计算失败", ex);
        }
    }

    public static String base64Encode(String input) {
        return Base64.getEncoder().encodeToString((input == null ? "" : input).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * AES-128-CBC/NoPadding（ZeroPadding 补齐至 16 字节块）+ URL-Safe Base64 无填充编码（对齐 JDB 协议）。
     */
    public static String aesCbcEncryptBase64Url(String plainText, String key, String iv) {
        try {
            Cipher cipher = Cipher.getInstance("AES/CBC/NoPadding");
            int blockSize = cipher.getBlockSize();
            byte[] dataBytes = (plainText == null ? "" : plainText).getBytes(StandardCharsets.UTF_8);
            int paddedLen = dataBytes.length;
            if (paddedLen % blockSize != 0) {
                paddedLen += (blockSize - paddedLen % blockSize);
            }
            byte[] padded = new byte[paddedLen];
            System.arraycopy(dataBytes, 0, padded, 0, dataBytes.length);
            SecretKeySpec keySpec = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "AES");
            IvParameterSpec ivSpec = new IvParameterSpec(iv.getBytes(StandardCharsets.UTF_8));
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, ivSpec);
            byte[] encrypted = cipher.doFinal(padded);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(encrypted);
        } catch (Exception ex) {
            throw new IllegalStateException("AES-CBC 加密失败: " + ex.getMessage(), ex);
        }
    }

    public static String aesCbcDecryptBase64Url(String cipherBase64Url, String key, String iv) {
        try {
            Cipher cipher = Cipher.getInstance("AES/CBC/NoPadding");
            SecretKeySpec keySpec = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "AES");
            IvParameterSpec ivSpec = new IvParameterSpec(iv.getBytes(StandardCharsets.UTF_8));
            cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec);
            byte[] decoded = Base64.getUrlDecoder().decode(cipherBase64Url);
            byte[] decrypted = cipher.doFinal(decoded);
            int end = decrypted.length;
            while (end > 0 && decrypted[end - 1] == 0) {
                end--;
            }
            return new String(decrypted, 0, end, StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new IllegalStateException("AES-CBC 解密失败: " + ex.getMessage(), ex);
        }
    }
}
