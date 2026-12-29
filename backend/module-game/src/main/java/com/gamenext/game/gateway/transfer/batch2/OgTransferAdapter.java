package com.gamenext.game.gateway.transfer.batch2;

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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * OG (Oriental Game) 真人视讯 Transfer 适配器（对齐旧版 OGVideoStrategy.java：TreeMap 字典序 + privateKey MD5 签名）。
 * 彻底移除旧版硬编码 PUBLIC_KEY / PRIVATE_KEY 常量，并去除 Redis 游标强依赖（统一复用 pullCursor）。
 */
@Slf4j
@Component
public class OgTransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "OG";

    public OgTransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    /**
     * 对齐旧版 ThirdGameUtil.convertToJsonString + md5Hex(sign + privateKey)：
     * 使用 TreeMap 按键字典序升序拼接 k=v&k=v，末尾附加 privateKey 后做 MD5 小写十六进制。
     */
    public static String computeSignature(Map<String, ?> params, String privateKey) {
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
        sb.append(privateKey == null ? "" : privateKey);
        return md5Hex(sb.toString());
    }

    /**
     * 对齐旧版 OGVideoStrategy.cleanNum：去除小数尾部多余 0，保证签名字符串与请求体数值格式一致。
     */
    public static BigDecimal stripTrailingZerosDecimal(BigDecimal amount) {
        if (amount == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal stripped = amount.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0, RoundingMode.UNNECESSARY) : stripped;
    }

    private String publicKey(TransferContext ctx) {
        String custom = ctx.extStringFirst("publicKey", "public_key");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.appId(), "publicKey");
    }

    private String privateKey(TransferContext ctx) {
        String custom = ctx.extStringFirst("privateKey", "private_key");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.apiSecret(), "privateKey");
    }

    private String operatorName(TransferContext ctx) {
        String custom = ctx.extStringFirst("operatorName", "operator_name");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.merchantCode(), "operatorName");
    }

    private Map<String, String> commonHeaders(TransferContext ctx) {
        return Map.of(
                "key", publicKey(ctx),
                "operator-name", operatorName(ctx)
        );
    }

    @Override
    public boolean registerPlayer(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return true;
        }
        String playerId = resolvePlayerId(ctx, userId);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("player_id", playerId);
        body.put("nickname", playerId);
        body.put("timestamp", System.currentTimeMillis());

        String url = ctx.requireApiGateway() + "/api/v2/platform/transfer-wallet/register";
        ThirdHttpResponse resp = httpClient.postJson(url, commonHeaders(ctx), body, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return false;
        }
        String code = textOrDefault(root, "rs_code", "");
        return "S-100".equals(code) || "S-121".equals(code);
    }

    @Override
    public BigDecimal getBalance(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return dryRunBalance(ctx);
        }
        String url = ctx.requireApiGateway() + "/api/v2/platform/transfer-wallet/get-balance?player_id="
                + encodeUrl(resolvePlayerId(ctx, userId));
        ThirdHttpResponse resp = httpClient.get(url, commonHeaders(ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || !"S-100".equals(textOrDefault(root, "rs_code", ""))) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return decimalOrZero(root, "current_balance");
    }

    @Override
    public TransferResult deposit(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "IN");
        }
        return executeTransfer(ctx, userId, amount.abs(), orderNo, "/api/v2/platform/transfer-wallet/deposit");
    }

    @Override
    public TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "OUT");
        }
        return executeTransfer(ctx, userId, amount.abs(), orderNo, "/api/v2/platform/transfer-wallet/withdraw");
    }

    private TransferResult executeTransfer(TransferContext ctx, Long userId, BigDecimal amount, String orderNo, String path) {
        BigDecimal cleanAmount = stripTrailingZerosDecimal(amount);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("player_id", resolvePlayerId(ctx, userId));
        body.put("transaction_id", orderNo);
        body.put("transfer_amount", cleanAmount);
        body.put("timestamp", System.currentTimeMillis());
        body.put("signature", computeSignature(body, privateKey(ctx)));

        String url = ctx.requireApiGateway() + path;
        ThirdHttpResponse resp = httpClient.postJson(url, commonHeaders(ctx), body, parseProxy(ctx));
        if (resp.error() != null) {
            TransferResult checked = checkTransfer(ctx, userId, orderNo);
            if (checked.isSuccess()) {
                checked.setAmount(amount.setScale(4, RoundingMode.HALF_UP));
                return checked;
            }
            return TransferResult.pending(orderNo, orderNo, amount.setScale(4, RoundingMode.HALF_UP), resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, orderNo, amount.setScale(4, RoundingMode.HALF_UP), "OG 转账响应解析失败", resp.body());
        }
        String code = textOrDefault(root, "rs_code", "");
        if (!"S-100".equals(code)) {
            return TransferResult.fail(orderNo, amount.setScale(4, RoundingMode.HALF_UP),
                    textOrDefault(root, "rs_message", "rs_code=" + code), resp.body());
        }
        TransferResult checked = checkTransfer(ctx, userId, orderNo);
        checked.setAmount(amount.setScale(4, RoundingMode.HALF_UP));
        return checked;
    }

    @Override
    public TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, BigDecimal.ZERO, "CHECK");
        }
        String url = ctx.requireApiGateway() + "/api/v2/platform/transaction/transfer-history?transaction_id="
                + encodeUrl(orderNo);
        ThirdHttpResponse resp = httpClient.get(url, commonHeaders(ctx), parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, orderNo, BigDecimal.ZERO, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, orderNo, BigDecimal.ZERO, "OG 查单响应解析失败", resp.body());
        }
        String code = textOrDefault(root, "rs_code", "");
        if ("S-100".equals(code)) {
            return TransferResult.ok(orderNo, orderNo, BigDecimal.ZERO, "OK", resp.body());
        }
        return TransferResult.fail(orderNo, BigDecimal.ZERO, textOrDefault(root, "rs_message", "rs_code=" + code), resp.body());
    }

    private Integer fetchDefaultBetLimit(TransferContext ctx) {
        String configured = ctx.extString("betLimit", "");
        if (StringUtils.hasText(configured)) {
            try {
                return Integer.parseInt(configured);
            } catch (NumberFormatException ignored) {
                // fallback to remote query
            }
        }
        String url = ctx.requireApiGateway() + "/api/v2/platform/operator/betlimit";
        ThirdHttpResponse resp = httpClient.get(url, commonHeaders(ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || !"S-100".equals(textOrDefault(root, "rs_code", ""))) {
            return null;
        }
        JsonNode records = root.path("records");
        if (!records.isArray() || records.isEmpty()) {
            return null;
        }
        return records.get(0).path("id").asInt(0);
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        Integer betLimit = fetchDefaultBetLimit(ctx);
        if (betLimit == null) {
            return "";
        }
        String playerId = resolvePlayerId(ctx, userId);
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("player_id", playerId);
        query.put("nickname", playerId);
        query.put("timestamp", System.currentTimeMillis());
        query.put("lang", ctx.lang());
        query.put("token", playerId);
        query.put("game_id", stripProviderPrefix(gameCode));
        query.put("betlimit", betLimit);
        query.put("signature", computeSignature(query, privateKey(ctx)));

        String url = ctx.requireApiGateway() + "/api/v2/platform/games/launch?" + buildEncodedQueryString(query);
        ThirdHttpResponse resp = httpClient.get(url, commonHeaders(ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || !"S-100".equals(textOrDefault(root, "rs_code", ""))) {
            return "";
        }
        return textOrDefault(root, "game_link", "");
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("OG_BAC_1", "OG Baccarat 1", "LIVE", ""),
                    buildCatalogItem("OG_DT_1", "OG Dragon Tiger 1", "LIVE", ""),
                    buildCatalogItem("OG_ROU_1", "OG Roulette 1", "LIVE", "")
            );
        }
        String url = ctx.gameUrl() + "/api/v2/platform/game/game-list";
        ThirdHttpResponse resp = httpClient.get(url, commonHeaders(ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        List<ThirdGameCatalogItem> items = new ArrayList<>();
        if (root == null || !"S-100".equals(textOrDefault(root, "rs_code", ""))) {
            return items;
        }
        JsonNode records = root.path("records");
        if (!records.isArray()) {
            return items;
        }
        for (JsonNode game : records) {
            if (!"Live Game".equalsIgnoreCase(textOrDefault(game, "game_type", ""))) {
                continue;
            }
            String gameId = textOrDefault(game, "game_id", "");
            if (!StringUtils.hasText(gameId)) {
                continue;
            }
            String gameName = textOrDefault(game, "game_name", gameId);
            String image = textOrDefault(game, "image", "");
            items.add(buildCatalogItem(gameId, gameName, "LIVE", image));
        }
        return items;
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        long fetchId = parseFetchId(cursor);
        String baseUrl = StringUtils.hasText(ctx.recordUrl()) ? ctx.recordUrl() : ctx.requireApiGateway();
        String url = baseUrl + "/api/v2/platform/transaction/history?fetch_id=" + fetchId + "&game_type_id=1";
        ThirdHttpResponse resp = httpClient.get(url, commonHeaders(ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        List<ThirdGameOrderItem> orders = new ArrayList<>();
        if (root == null || !"S-100".equals(textOrDefault(root, "rs_code", ""))) {
            return orders;
        }
        JsonNode records = root.path("records");
        if (!records.isArray()) {
            return orders;
        }
        for (JsonNode n : records) {
            Long userId = ctx.extractUserId(textOrDefault(n, "player_id", ""));
            if (userId == null) {
                continue;
            }
            String txId = textOrDefault(n, "transaction_id", "");
            if (!StringUtils.hasText(txId)) {
                continue;
            }
            String gameId = textOrDefault(n, "game_id", "UNKNOWN");
            String roundId = textOrDefault(n, "round_id", txId);
            BigDecimal bet = decimalOrZero(n, "debit_amount").abs();
            BigDecimal win = decimalOrZero(n, "credit_amount").max(BigDecimal.ZERO);

            orders.add(ThirdGameOrderItem.builder()
                    .roundOrderNo("OG_" + txId)
                    .externalRoundId(roundId)
                    .externalTxId(txId)
                    .userId(userId)
                    .gameCode(normalizeGameCode(gameId))
                    .betAmount(bet)
                    .validBetAmount(bet)
                    .winAmount(win)
                    .outcome(win.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE")
                    .currency(ctx.currency())
                    .betTime(parseEpochOrIso(n.get("debit_at"), end))
                    .settleTime(parseEpochOrIso(n.get("credit_at"), end))
                    .rawPayload(n.toString())
                    .build());
        }
        return orders;
    }

    private long parseFetchId(String cursor) {
        if (!StringUtils.hasText(cursor)) {
            return 1L;
        }
        String trimmed = cursor.trim();
        try {
            long val = Long.parseLong(trimmed);
            return val > 0 ? val : 1L;
        } catch (NumberFormatException ignored) {
            return 1L;
        }
    }
}
