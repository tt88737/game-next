package com.gamenext.game.gateway.transfer.batch3;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.http.ThirdHttpClient;
import com.gamenext.common.http.ThirdHttpResponse;
import com.gamenext.game.gateway.transfer.AbstractTransferGameAdapter;
import com.gamenext.game.gateway.transfer.ThirdGameCatalogItem;
import com.gamenext.game.gateway.transfer.ThirdGameOrderItem;
import com.gamenext.game.gateway.transfer.TransferContext;
import com.gamenext.game.gateway.transfer.TransferResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * BETBY 体育厂商 Transfer 适配器（对齐旧版 BETBYStrategy.java：TreeMap 排序参数 + secretKey MD5 签名）。
 */
@Slf4j
@Component
public class BetbyTransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "BETBY";
    private static final DateTimeFormatter BETBY_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:00");

    public BetbyTransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    private String secretKey(TransferContext ctx) {
        String custom = ctx.extStringFirst("secretKey", "SecretKey");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.apiSecret(), "secretKey/apiSecret");
    }

    private String brandId(TransferContext ctx) {
        String custom = ctx.extStringFirst("brandId", "BrandId");
        // 移除旧版硬编码 brandId=1062，全部从配置读取
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.merchantCode(), "brandId/merchantCode");
    }

    private Map<String, Object> baseParams(TransferContext ctx) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("requestId", generateRequestId());
        String rawBrand = brandId(ctx);
        try {
            params.put("brandId", Long.parseLong(rawBrand));
        } catch (NumberFormatException ignored) {
            params.put("brandId", rawBrand);
        }
        return params;
    }

    private String generateRequestId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    /**
     * BETBY 签名算法：TreeMap 字典序拼接 key=value&... + secretKey -> MD5 小写十六进制。
     */
    public static String computeHash(Map<String, ?> params, String secretKey) {
        Map<String, Object> sorted = new TreeMap<>();
        if (params != null) {
            for (Map.Entry<String, ?> entry : params.entrySet()) {
                if (StringUtils.hasText(entry.getKey()) && entry.getValue() != null) {
                    sorted.put(entry.getKey(), entry.getValue());
                }
            }
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Object> entry : sorted.entrySet()) {
            if (!sb.isEmpty()) {
                sb.append('&');
            }
            sb.append(entry.getKey()).append('=').append(entry.getValue());
        }
        sb.append(secretKey == null ? "" : secretKey);
        return md5Hex(sb.toString());
    }

    @Override
    public boolean registerPlayer(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return true;
        }
        String playerId = resolvePlayerId(ctx, userId);
        Map<String, Object> params = baseParams(ctx);
        params.put("playerId", playerId);
        params.put("playerName", playerId);
        params.put("currency", ctx.currency());
        params.put("country", ctx.extString("country", "BR"));
        params.put("language", ctx.lang());

        String hash = computeHash(params, secretKey(ctx));
        String url = ctx.requireApiGateway() + "/player/create?hash=" + hash;
        ThirdHttpResponse resp = httpClient.postJson(url, Map.of(), params, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return false;
        }
        String code = root.path("error").asText("");
        return "0".equals(code) || "B_01".equals(code);
    }

    @Override
    public BigDecimal getBalance(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return dryRunBalance(ctx);
        }
        Map<String, Object> params = baseParams(ctx);
        params.put("playerId", resolvePlayerId(ctx, userId));

        String hash = computeHash(params, secretKey(ctx));
        String url = ctx.requireApiGateway() + "/player/balance?hash=" + hash;
        ThirdHttpResponse resp = httpClient.postJson(url, Map.of(), params, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || !"0".equals(root.path("error").asText(""))) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return decimalOrZero(root, "balance");
    }

    @Override
    public TransferResult deposit(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "IN");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, "/payment/player/deposit");
    }

    @Override
    public TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "OUT");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, "/payment/player/withdrawal");
    }

    private TransferResult performTransfer(TransferContext ctx, Long userId, BigDecimal amount,
                                           String orderNo, String path) {
        BigDecimal abs = amount.stripTrailingZeros();
        Map<String, Object> params = baseParams(ctx);
        params.put("playerId", resolvePlayerId(ctx, userId));
        params.put("currency", ctx.currency());
        params.put("amount", abs.toPlainString());
        params.put("extTransId", orderNo);

        String hash = computeHash(params, secretKey(ctx));
        String url = ctx.requireApiGateway() + path + "?hash=" + hash;
        ThirdHttpResponse resp = httpClient.postJson(url, Map.of(), params, parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", amount, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", amount, "响应无法解析", resp.body());
        }
        String code = root.path("error").asText("");
        if ("0".equals(code)) {
            String extTxId = root.path("transId").asText(orderNo);
            return TransferResult.ok(orderNo, extTxId, amount, "OK", resp.body());
        }
        return TransferResult.fail(orderNo, amount, "error=" + code, resp.body());
    }

    @Override
    public TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, BigDecimal.ZERO, "CHECK");
        }
        // 修复旧版 checkTransferStatus 将原始 sign 明文塞入 body hash 且丢弃业务参数的缺陷
        Map<String, Object> params = baseParams(ctx);
        params.put("extTransId", orderNo);
        String hash = computeHash(params, secretKey(ctx));
        String url = ctx.requireApiGateway() + "/payment/player/checkTrans?hash=" + hash;

        ThirdHttpResponse resp = httpClient.postJson(url, Map.of(), params, parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, "查单响应为空", resp.body());
        }
        String code = root.path("error").asText("");
        if ("0".equals(code)) {
            String extTxId = root.path("transId").asText(orderNo);
            return TransferResult.ok(orderNo, extTxId, BigDecimal.ZERO, "OK", resp.body());
        }
        return TransferResult.fail(orderNo, BigDecimal.ZERO, "error=" + code, resp.body());
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        String playerId = resolvePlayerId(ctx, userId);
        Map<String, Object> params = baseParams(ctx);
        params.put("playerId", playerId);
        String hash = computeHash(params, secretKey(ctx));
        String url = ctx.requireApiGateway() + "/player/getToken?hash=" + hash;
        ThirdHttpResponse resp = httpClient.postJson(url, Map.of(), params, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || !"0".equals(root.path("error").asText(""))) {
            return "";
        }
        String token = root.path("token").asText("");
        if (!StringUtils.hasText(token)) {
            return "";
        }
        String platform = StringUtils.hasText(device)
                && ("H5".equalsIgnoreCase(device) || "MOBILE".equalsIgnoreCase(device) || device.toUpperCase(Locale.ROOT).contains("APP"))
                ? "mobile" : "web";
        String extGame = stripProviderPrefix(gameCode);
        if (!StringUtils.hasText(extGame)) {
            extGame = ctx.extString("defaultGameCode", "betby_lobby");
        }
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("token", token);
        query.put("gameCode", extGame);
        query.put("platform", platform);
        query.put("language", ctx.lang());
        query.put("playerId", playerId);
        query.put("brandId", brandId(ctx));
        query.put("currency", ctx.currency());
        String loginBase = StringUtils.hasText(ctx.gameUrl()) ? ctx.gameUrl() : ctx.requireApiGateway();
        return loginBase + "?" + buildEncodedQueryString(query);
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("betby_lobby", "BETBY Sports Lobby", "SPORTS", "")
            );
        }
        // 旧版 BETBY 未提供游戏目录同步接口
        return List.of();
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        String recordBase = StringUtils.hasText(ctx.recordUrl()) ? ctx.recordUrl() : ctx.requireApiGateway();
        int offsetHours = ctx.extInt("offsetHours", 0);
        String startStr = start.plusHours(offsetHours).format(BETBY_TIME_FMT);
        String endStr = end.plusHours(offsetHours).format(BETBY_TIME_FMT);

        List<ThirdGameOrderItem> orders = new ArrayList<>();
        int page = 1;
        while (true) {
            Map<String, Object> params = baseParams(ctx);
            params.put("startTime", startStr);
            params.put("endTime", endStr);
            params.put("size", 5000);
            params.put("page", page);

            String hash = computeHash(params, secretKey(ctx));
            String url = recordBase + "/game?hash=" + hash;
            ThirdHttpResponse resp = httpClient.postJson(url, Map.of(), params, parseProxy(ctx));
            JsonNode root = parseJson(resp.body());
            if (root == null || !"0".equals(root.path("error").asText(""))) {
                break;
            }
            if (root.path("total").asInt(0) == 0) {
                break;
            }
            JsonNode records = root.path("records");
            if (!records.isArray() || records.isEmpty()) {
                break;
            }
            for (JsonNode n : records) {
                if (!"end".equalsIgnoreCase(textOrDefault(n, "roundStatus", ""))) {
                    continue;
                }
                Long userId = ctx.extractUserId(textOrDefault(n, "playerId", ""));
                if (userId == null) {
                    continue;
                }
                String roundId = textOrDefault(n, "roundId", "");
                if (!StringUtils.hasText(roundId)) {
                    continue;
                }
                BigDecimal bet = decimalOrZero(n, "bets").abs();
                BigDecimal win = decimalOrZero(n, "wins").max(BigDecimal.ZERO);
                orders.add(ThirdGameOrderItem.builder()
                        .roundOrderNo("BETBY_" + roundId)
                        .externalRoundId(roundId)
                        .externalTxId(roundId)
                        .userId(userId)
                        .gameCode(normalizeGameCode("BETBY_LOBBY"))
                        .betAmount(bet)
                        .validBetAmount(bet)
                        .winAmount(win)
                        .outcome(win.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE")
                        .currency(ctx.currency())
                        .betTime(parseEpochOrIso(n.get("startTime"), end))
                        .settleTime(parseEpochOrIso(n.get("endTime"), end))
                        .rawPayload(n.toString())
                        .build());
            }
            int pages = root.path("pages").asInt(1);
            if (page >= pages) {
                break;
            }
            page++;
        }
        return orders;
    }
}
