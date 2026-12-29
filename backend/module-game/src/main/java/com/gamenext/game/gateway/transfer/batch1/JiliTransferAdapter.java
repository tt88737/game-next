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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JILI 厂商 Transfer 适配器（对齐旧版 JILIStrategy.java：KeyG UTC-4 yyMMd + MD5 签名）。
 */
@Slf4j
@Component
public class JiliTransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "JILI";
    private static final DateTimeFormatter KEY_G_DATE_FMT = DateTimeFormatter.ofPattern("yyMMd");
    private static final DateTimeFormatter ORDER_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final String DEFAULT_KEY_PADDING = "000000";

    public JiliTransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    /**
     * 计算 JILI KeyG：UTC-4 日期（yyMMd）+ AgentId + AgentKey 做 MD5 小写十六进制。
     */
    public static String computeKeyG(String agentId, String agentKey, LocalDateTime utcNow) {
        String datePart = utcNow.minusHours(4).format(KEY_G_DATE_FMT);
        return md5Hex(datePart + agentId + agentKey);
    }

    /**
     * 计算 JILI 请求参数 Key：random6 + md5(queryString + keyG) + random6。
     */
    public static String computeKey(String queryString, String agentId, String agentKey, LocalDateTime utcNow) {
        String keyG = computeKeyG(agentId, agentKey, utcNow);
        return DEFAULT_KEY_PADDING + md5Hex(queryString + keyG) + DEFAULT_KEY_PADDING;
    }

    private Map<String, Object> signParams(Map<String, Object> params, TransferContext ctx) {
        String agentId = requireConfig(ctx, ctx.extStringFirst("agentId", "AgentId").isEmpty()
                ? (StringUtils.hasText(ctx.merchantCode()) ? ctx.merchantCode() : ctx.appId())
                : ctx.extStringFirst("agentId", "AgentId"), "agentId");
        String agentKey = requireConfig(ctx, ctx.extStringFirst("agentKey", "AgentKey").isEmpty()
                ? ctx.apiSecret()
                : ctx.extStringFirst("agentKey", "AgentKey"), "agentKey");

        Map<String, Object> signed = new LinkedHashMap<>(params);
        String raw = buildQueryString(signed);
        raw = StringUtils.hasText(raw) ? raw + "&AgentId=" + agentId : "AgentId=" + agentId;
        String key = computeKey(raw, agentId, agentKey, LocalDateTime.now(ZoneOffset.UTC));
        signed.put("Key", key);
        signed.put("AgentId", agentId);
        return signed;
    }

    @Override
    public boolean registerPlayer(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return true;
        }
        String url = ctx.requireApiGateway() + "/CreateMember";
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("Account", resolvePlayerId(ctx, userId));
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), signParams(params, ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return false;
        }
        int code = root.path("ErrorCode").asInt(-1);
        return code == 0 || code == 101;
    }

    @Override
    public BigDecimal getBalance(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return dryRunBalance(ctx);
        }
        String url = ctx.requireApiGateway() + "/GetMemberInfo";
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("Accounts", resolvePlayerId(ctx, userId));
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), signParams(params, ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || root.path("ErrorCode").asInt(-1) != 0) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        JsonNode data = root.path("Data");
        if (!data.isArray() || data.isEmpty()) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return decimalOrZero(data.get(0), "Balance");
    }

    @Override
    public TransferResult deposit(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "IN");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, 2);
    }

    @Override
    public TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "OUT");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, 3);
    }

    private TransferResult performTransfer(TransferContext ctx, Long userId, BigDecimal amount, String orderNo, int transferType) {
        String url = ctx.requireApiGateway() + "/ExchangeTransferByAgentId";
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("Account", resolvePlayerId(ctx, userId));
        params.put("TransactionId", orderNo);
        params.put("Amount", amount.setScale(4, RoundingMode.HALF_UP).toPlainString());
        params.put("TransferType", String.valueOf(transferType));

        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), signParams(params, ctx), parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", amount, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", amount, "响应无法解析", resp.body());
        }
        int code = root.path("ErrorCode").asInt(-1);
        if (code != 0) {
            return TransferResult.fail(orderNo, amount, root.path("Message").asText("ErrorCode=" + code), resp.body());
        }
        String extTxId = root.path("Data").path("TransactionId").asText(orderNo);
        return TransferResult.ok(orderNo, extTxId, amount, "OK", resp.body());
    }

    @Override
    public TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, BigDecimal.ZERO, "CHECK");
        }
        String url = ctx.requireApiGateway() + "/CheckTransferByTransactionId";
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("TransactionId", orderNo);
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), signParams(params, ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, "查单响应为空", resp.body());
        }
        int code = root.path("ErrorCode").asInt(-1);
        if (code == 0) {
            return TransferResult.ok(orderNo, orderNo, BigDecimal.ZERO, "OK", resp.body());
        }
        return TransferResult.fail(orderNo, BigDecimal.ZERO, root.path("Message").asText("ErrorCode=" + code), resp.body());
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        String url = ctx.requireApiGateway() + "/LoginWithoutRedirect";
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("Account", resolvePlayerId(ctx, userId));
        params.put("GameId", stripProviderPrefix(gameCode));
        params.put("Lang", ctx.lang());
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), signParams(params, ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || root.path("ErrorCode").asInt(-1) != 0) {
            return "";
        }
        return root.path("Data").asText("");
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("1", "Fortune Gems", "SLOT", ""),
                    buildCatalogItem("51", "Money Coming", "SLOT", ""),
                    buildCatalogItem("119", "Mega Fishing", "FISHING", "")
            );
        }
        String baseUrl = StringUtils.hasText(ctx.gameUrl()) ? ctx.gameUrl() : ctx.requireApiGateway();
        String url = baseUrl + "/GetGameList";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), signParams(new LinkedHashMap<>(), ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        List<ThirdGameCatalogItem> items = new ArrayList<>();
        if (root == null || root.path("ErrorCode").asInt(-1) != 0) {
            return items;
        }
        JsonNode data = root.path("Data");
        if (!data.isArray()) {
            return items;
        }
        for (JsonNode game : data) {
            int categoryId = game.path("GameCategoryId").asInt(0);
            if (categoryId != 1 && categoryId != 5) {
                continue;
            }
            String gameId = textOrDefault(game, "GameId", "");
            if (!StringUtils.hasText(gameId)) {
                continue;
            }
            String name = game.path("name").path("en-US").asText("");
            if (!StringUtils.hasText(name)) {
                name = game.path("name").path("zh-CN").asText(gameId);
            }
            String category = categoryId == 5 ? "FISHING" : "SLOT";
            items.add(buildCatalogItem(gameId, name, category, ""));
        }
        return items;
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        String url = ctx.requireApiGateway() + "/GetBetRecordByTime";
        int offsetHours = ctx.extInt("offsetHours", 0);
        String startStr = start.plusHours(offsetHours).minusMinutes(5).format(ORDER_TIME_FMT);
        String endStr = end.plusHours(offsetHours).minusMinutes(5).format(ORDER_TIME_FMT);

        List<ThirdGameOrderItem> orders = new ArrayList<>();
        int page = 1;
        while (true) {
            Map<String, Object> params = new LinkedHashMap<>();
            params.put("StartTime", startStr);
            params.put("EndTime", endStr);
            params.put("Page", page);
            params.put("PageLimit", 10000);
            ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), signParams(params, ctx), parseProxy(ctx));
            JsonNode root = parseJson(resp.body());
            if (root == null || root.path("ErrorCode").asInt(-1) != 0) {
                break;
            }
            JsonNode data = root.path("Data");
            JsonNode result = data.path("Result");
            if (!result.isArray() || result.isEmpty()) {
                break;
            }
            for (JsonNode n : result) {
                Long userId = ctx.extractUserId(textOrDefault(n, "Account", ""));
                if (userId == null) {
                    continue;
                }
                String wagersId = textOrDefault(n, "WagersId", "");
                if (!StringUtils.hasText(wagersId)) {
                    continue;
                }
                BigDecimal bet = decimalOrZero(n, "BetAmount").abs();
                BigDecimal payoff = decimalOrZero(n, "PayoffAmount").max(BigDecimal.ZERO);
                String gameId = textOrDefault(n, "GameId", "UNKNOWN");
                orders.add(ThirdGameOrderItem.builder()
                        .roundOrderNo("JILI_" + wagersId)
                        .externalRoundId(wagersId)
                        .externalTxId(wagersId)
                        .userId(userId)
                        .gameCode(normalizeGameCode(gameId))
                        .betAmount(bet)
                        .validBetAmount(bet)
                        .winAmount(payoff)
                        .outcome(payoff.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE")
                        .currency(ctx.currency())
                        .betTime(parseEpochOrIso(n.get("WagersTime"), end))
                        .settleTime(parseEpochOrIso(n.get("SettlementTime"), end))
                        .rawPayload(n.toString())
                        .build());
            }
            int totalPages = data.path("Pagination").path("TotalPages").asInt(1);
            if (page >= totalPages) {
                break;
            }
            page++;
        }
        return orders;
    }
}
