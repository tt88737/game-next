package com.gamenext.game.gateway.transfer.batch1;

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
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * PG Soft 厂商 Transfer/Seamless 兼容适配器（标准 operator_token / secret_key 参数）。
 */
@Slf4j
@Component
public class PgTransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "PG_SOFT";

    public PgTransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    private Map<String, Object> baseForm(TransferContext ctx) {
        String customToken = ctx.extStringFirst("operatorToken", "operator_token");
        String fallbackToken = StringUtils.hasText(ctx.appId()) ? ctx.appId() : ctx.merchantCode();
        String operatorToken = requireConfig(ctx, StringUtils.hasText(customToken) ? customToken : fallbackToken, "operator_token");

        String customSecret = ctx.extStringFirst("secretKey", "secret_key");
        String secretKey = requireConfig(ctx, StringUtils.hasText(customSecret) ? customSecret : ctx.apiSecret(), "secret_key");

        Map<String, Object> form = new LinkedHashMap<>();
        form.put("operator_token", operatorToken);
        form.put("secret_key", secretKey);
        return form;
    }

    private String traceId() {
        return UUID.randomUUID().toString();
    }

    @Override
    public boolean registerPlayer(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return true;
        }
        String playerId = resolvePlayerId(ctx, userId);
        Map<String, Object> form = baseForm(ctx);
        form.put("player_name", playerId);
        form.put("nickname", playerId);
        form.put("currency", ctx.currency());

        String url = ctx.requireApiGateway() + "/v1/Player/Create?trace_id=" + traceId();
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return false;
        }
        JsonNode err = root.get("error");
        if (err == null || err.isNull()) {
            return true;
        }
        return "1305".equals(err.path("code").asText(""));
    }

    @Override
    public BigDecimal getBalance(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return dryRunBalance(ctx);
        }
        Map<String, Object> form = baseForm(ctx);
        form.put("player_name", resolvePlayerId(ctx, userId));

        String url = ctx.requireApiGateway() + "/v3/Cash/GetPlayerWallet?trace_id=" + traceId();
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || (root.hasNonNull("error"))) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return decimalOrZero(root.path("data"), "cashBalance");
    }

    @Override
    public TransferResult deposit(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "IN");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, "/v3/Cash/TransferIn");
    }

    @Override
    public TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "OUT");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, "/v3/Cash/TransferOut");
    }

    private TransferResult performTransfer(TransferContext ctx, Long userId, BigDecimal amount, String orderNo, String path) {
        Map<String, Object> form = baseForm(ctx);
        form.put("player_name", resolvePlayerId(ctx, userId));
        form.put("amount", amount.setScale(2, RoundingMode.HALF_UP).toPlainString());
        form.put("transfer_reference", orderNo);
        form.put("currency", ctx.currency());

        String url = ctx.requireApiGateway() + path + "?trace_id=" + traceId();
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", amount, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", amount, "响应无法解析", resp.body());
        }
        if (root.hasNonNull("error")) {
            JsonNode err = root.get("error");
            return TransferResult.fail(orderNo, amount, err.path("message").asText(err.path("code").asText("ERROR")), resp.body());
        }
        String extTxId = root.path("data").path("transactionId").asText(orderNo);
        return TransferResult.ok(orderNo, extTxId, amount, "OK", resp.body());
    }

    @Override
    public TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, BigDecimal.ZERO, "CHECK");
        }
        Map<String, Object> form = baseForm(ctx);
        form.put("player_name", resolvePlayerId(ctx, userId));
        form.put("transfer_reference", orderNo);

        String url = ctx.requireApiGateway() + "/v3/Cash/GetSingleTransaction?trace_id=" + traceId();
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, "查单响应为空", resp.body());
        }
        if (root.hasNonNull("error")) {
            JsonNode err = root.get("error");
            return TransferResult.fail(orderNo, BigDecimal.ZERO, err.path("message").asText(err.path("code").asText("ERROR")), resp.body());
        }
        String extTxId = root.path("data").path("transactionId").asText(orderNo);
        return TransferResult.ok(orderNo, extTxId, BigDecimal.ZERO, "OK", resp.body());
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        String customToken = ctx.extStringFirst("operatorToken", "operator_token");
        String fallbackToken = StringUtils.hasText(ctx.appId()) ? ctx.appId() : ctx.merchantCode();
        String operatorToken = requireConfig(ctx, StringUtils.hasText(customToken) ? customToken : fallbackToken, "operator_token");
        String baseUrl = StringUtils.hasText(ctx.gameUrl()) ? ctx.gameUrl() : ctx.requireApiGateway();
        String extGameId = stripProviderPrefix(gameCode);
        String ops = resolvePlayerId(ctx, userId) + "_" + System.currentTimeMillis();
        StringBuilder sb = new StringBuilder(baseUrl)
                .append("/").append(encodeUrl(extGameId))
                .append("/index.html?btt=1")
                .append("&ot=").append(encodeUrl(operatorToken))
                .append("&ops=").append(encodeUrl(ops))
                .append("&l=").append(encodeUrl(ctx.lang()));
        if (StringUtils.hasText(returnUrl)) {
            sb.append("&f=").append(encodeUrl(returnUrl.trim()));
        }
        return sb.toString();
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("65", "Mahjong Ways", "SLOT", ""),
                    buildCatalogItem("126", "Fortune Tiger", "SLOT", ""),
                    buildCatalogItem("98", "Fortune Ox", "SLOT", "")
            );
        }
        Map<String, Object> form = baseForm(ctx);
        form.put("currency", ctx.currency());
        String url = ctx.requireApiGateway() + "/v2/Game/Get?trace_id=" + traceId();
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        List<ThirdGameCatalogItem> items = new ArrayList<>();
        if (root == null || root.hasNonNull("error")) {
            return items;
        }
        JsonNode data = root.path("data");
        if (!data.isArray()) {
            return items;
        }
        for (JsonNode game : data) {
            String gameId = textOrDefault(game, "gameId", "");
            if (!StringUtils.hasText(gameId)) {
                continue;
            }
            String gameName = textOrDefault(game, "gameName", gameId);
            items.add(buildCatalogItem(gameId, gameName, "SLOT", ""));
        }
        return items;
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        String baseUrl = StringUtils.hasText(ctx.recordUrl()) ? ctx.recordUrl() : ctx.requireApiGateway();
        long fromMs = start.toInstant(ZoneOffset.UTC).toEpochMilli();
        long toMs = end.toInstant(ZoneOffset.UTC).toEpochMilli();

        Map<String, Object> form = baseForm(ctx);
        form.put("from_time", fromMs);
        form.put("to_time", toMs);
        form.put("count", 1500);

        String url = baseUrl + "/v4/Bet/GetHistoryForSpecificTimeRange?trace_id=" + traceId();
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        List<ThirdGameOrderItem> orders = new ArrayList<>();
        if (root == null || root.hasNonNull("error")) {
            return orders;
        }
        JsonNode data = root.path("data");
        if (!data.isArray()) {
            return orders;
        }
        for (JsonNode n : data) {
            Long userId = ctx.extractUserId(textOrDefault(n, "playerName", ""));
            if (userId == null) {
                continue;
            }
            String betId = textOrDefault(n, "betId", "");
            if (!StringUtils.hasText(betId)) {
                continue;
            }
            String parentBetId = textOrDefault(n, "parentBetId", betId);
            BigDecimal bet = decimalOrZero(n, "betAmount").abs();
            BigDecimal win = decimalOrZero(n, "winAmount").max(BigDecimal.ZERO);
            String gameId = textOrDefault(n, "gameId", "UNKNOWN");
            orders.add(ThirdGameOrderItem.builder()
                    .roundOrderNo("PG_" + betId)
                    .externalRoundId(parentBetId)
                    .externalTxId(betId)
                    .userId(userId)
                    .gameCode(normalizeGameCode(gameId))
                    .betAmount(bet)
                    .validBetAmount(bet)
                    .winAmount(win)
                    .outcome(win.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE")
                    .currency(textOrDefault(n, "currency", ctx.currency()))
                    .betTime(parseEpochOrIso(n.get("betTime"), end))
                    .settleTime(parseEpochOrIso(n.get("betEndTime"), end))
                    .rawPayload(n.toString())
                    .build());
        }
        return orders;
    }
}
