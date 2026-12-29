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
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * MG (Microgaming) Transfer 适配器：
 * 合并旧版 MGStrategy（SLOTS/FISHING）与 MGVideoStrategy（MICROGAMINGLIVE），
 * 支持 OAuth2 client_credentials Token 缓存与统一游标拉单，零硬编码密钥。
 */
@Slf4j
@Component
public class MgTransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "MG";
    private static final int DEFAULT_BET_LIMIT = 1000;
    private static final Set<String> SUPPORTED_CHANNELS = Set.of("SLOTS", "FISHING", "MICROGAMINGLIVE");

    private final ConcurrentHashMap<String, CachedToken> tokenCache = new ConcurrentHashMap<>();

    private record CachedToken(String authHeader, long expireAtMs) {
        boolean isValid(long nowMs) {
            return StringUtils.hasText(authHeader) && nowMs < expireAtMs;
        }
    }

    public MgTransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    /**
     * 规范化基础域名/URL：兼容旧版不带协议的 host 与新版完整 URL。
     */
    public static String normalizeBaseUrl(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "";
        }
        String trimmed = raw.trim().replaceAll("/+$", "");
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        return "https://" + trimmed;
    }

    private String clientId(TransferContext ctx) {
        String custom = ctx.extStringFirst("clientId", "client_id");
        String fallback = StringUtils.hasText(ctx.appId()) ? ctx.appId() : ctx.merchantCode();
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : fallback, "clientId");
    }

    private String clientSecret(TransferContext ctx) {
        String custom = ctx.extStringFirst("clientSecret", "client_secret");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.apiSecret(), "clientSecret");
    }

    private String grantType(TransferContext ctx) {
        return ctx.extString("grantType", "client_credentials");
    }

    private String tokenBaseUrl(TransferContext ctx) {
        String custom = ctx.extStringFirst("tokenUrl", "authUrl");
        return normalizeBaseUrl(StringUtils.hasText(custom) ? custom : ctx.requireApiGateway());
    }

    private String apiBaseUrl(TransferContext ctx) {
        return normalizeBaseUrl(ctx.requireApiGateway());
    }

    private String gameBaseUrl(TransferContext ctx) {
        String custom = ctx.gameUrl();
        return normalizeBaseUrl(StringUtils.hasText(custom) ? custom : ctx.requireApiGateway());
    }

    private String fetchAuthHeader(TransferContext ctx) {
        String cid = clientId(ctx);
        String tokenBase = tokenBaseUrl(ctx);
        String cacheKey = tokenBase + "|" + cid;
        long now = System.currentTimeMillis();
        CachedToken cached = tokenCache.get(cacheKey);
        if (cached != null && cached.isValid(now)) {
            return cached.authHeader();
        }
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("client_id", cid);
        form.put("client_secret", clientSecret(ctx));
        form.put("grant_type", grantType(ctx));

        String url = tokenBase + "/connect/token";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return "";
        }
        String accessToken = textOrDefault(root, "access_token", "");
        if (!StringUtils.hasText(accessToken)) {
            return "";
        }
        String tokenType = textOrDefault(root, "token_type", "Bearer");
        long expiresInSec = root.path("expires_in").asLong(300L);
        long ttlMs = Math.max(30L, expiresInSec - 60L) * 1000L;
        String header = tokenType + " " + accessToken;
        tokenCache.put(cacheKey, new CachedToken(header, now + ttlMs));
        return header;
    }

    private Map<String, String> authHeaders(TransferContext ctx) {
        String auth = fetchAuthHeader(ctx);
        return StringUtils.hasText(auth) ? Map.of("Authorization", auth) : Map.of();
    }

    @Override
    public boolean registerPlayer(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return true;
        }
        String cid = clientId(ctx);
        String playerId = resolvePlayerId(ctx, userId);
        String url = apiBaseUrl(ctx) + "/api/v1/agents/" + encodeUrl(cid) + "/players";

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("playerId", playerId);
        body.put("isLocked", false);
        body.put("createdDateUTC", LocalDateTime.now(ZoneOffset.UTC).toString() + "Z");

        ThirdHttpResponse resp = httpClient.postJson(url, authHeaders(ctx), body, parseProxy(ctx));
        if (resp.statusCode() == 409) {
            return true;
        }
        JsonNode root = parseJson(resp.body());
        return root != null && root.hasNonNull("playerId");
    }

    @Override
    public BigDecimal getBalance(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return dryRunBalance(ctx);
        }
        String cid = clientId(ctx);
        String playerId = resolvePlayerId(ctx, userId);
        String url = apiBaseUrl(ctx) + "/api/v1/agents/" + encodeUrl(cid)
                + "/players/" + encodeUrl(playerId) + "?properties=balance";
        ThirdHttpResponse resp = httpClient.get(url, authHeaders(ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return resolveBalanceDecimal(root, "balance", "total");
    }

    @Override
    public TransferResult deposit(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "IN");
        }
        return executeWalletTransaction(ctx, userId, amount.abs(), orderNo, "Deposit");
    }

    @Override
    public TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "OUT");
        }
        return executeWalletTransaction(ctx, userId, amount.abs(), orderNo, "Withdraw");
    }

    private TransferResult executeWalletTransaction(TransferContext ctx, Long userId, BigDecimal amount, String orderNo, String type) {
        String cid = clientId(ctx);
        String playerId = resolvePlayerId(ctx, userId);
        String url = apiBaseUrl(ctx) + "/api/v1/agents/" + encodeUrl(cid) + "/WalletTransactions";
        BigDecimal scaled = amount.setScale(4, RoundingMode.HALF_UP);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("Type", type);
        body.put("playerId", playerId);
        body.put("amount", scaled);
        if (StringUtils.hasText(orderNo)) {
            body.put("idempotencyKey", orderNo);
            body.put("externalTransactionId", orderNo);
        }

        Map<String, String> headers = authHeaders(ctx);
        ThirdHttpResponse resp = httpClient.postJson(url, headers, body, parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", scaled, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", scaled, "MG 转账响应解析失败", resp.body());
        }
        String txId = textOrDefault(root, "id", "");
        if (!StringUtils.hasText(txId)) {
            String err = textOrDefault(root, "message", textOrDefault(root, "error", "MG 未返回交易ID"));
            return TransferResult.fail(orderNo, scaled, err, resp.body());
        }
        String status = textOrDefault(root, "status", "");
        if ("Succeeded".equalsIgnoreCase(status)) {
            return TransferResult.ok(orderNo, txId, scaled, "OK", resp.body());
        }
        TransferResult checked = checkWalletTransaction(ctx, headers, orderNo, txId);
        checked.setAmount(scaled);
        return checked;
    }

    @Override
    public TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, BigDecimal.ZERO, "CHECK");
        }
        return checkWalletTransaction(ctx, authHeaders(ctx), orderNo, orderNo);
    }

    private TransferResult checkWalletTransaction(TransferContext ctx, Map<String, String> headers, String orderNo, String txId) {
        String cid = clientId(ctx);
        String url = apiBaseUrl(ctx) + "/api/v1/agents/" + encodeUrl(cid) + "/WalletTransactions/" + encodeUrl(txId);
        ThirdHttpResponse resp = httpClient.get(url, headers, parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, txId, BigDecimal.ZERO, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, txId, BigDecimal.ZERO, "MG 查单响应解析失败", resp.body());
        }
        String status = textOrDefault(root, "status", "");
        if ("Succeeded".equalsIgnoreCase(status)) {
            return TransferResult.ok(orderNo, txId, BigDecimal.ZERO, "OK", resp.body());
        }
        if ("Pending".equalsIgnoreCase(status) || "Processing".equalsIgnoreCase(status)) {
            return TransferResult.pending(orderNo, txId, BigDecimal.ZERO, "status=" + status, resp.body());
        }
        return TransferResult.fail(orderNo, BigDecimal.ZERO, "status=" + status, resp.body());
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        String cid = clientId(ctx);
        String playerId = resolvePlayerId(ctx, userId);
        String url = apiBaseUrl(ctx) + "/api/v1/agents/" + encodeUrl(cid)
                + "/players/" + encodeUrl(playerId) + "/sessions";

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("contentCode", stripProviderPrefix(gameCode));
        body.put("Platform", "PC".equalsIgnoreCase(device) || "DESKTOP".equalsIgnoreCase(device) ? "Desktop" : "Mobile");
        body.put("langCode", ctx.lang());

        ThirdHttpResponse resp = httpClient.postJson(url, authHeaders(ctx), body, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        return root == null ? "" : textOrDefault(root, "url", "");
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("SMG_immortalRomance", "Immortal Romance", "SLOT", ""),
                    buildCatalogItem("SFG_WDGoldBlastFishing", "Gold Blast Fishing", "FISHING", ""),
                    buildCatalogItem("MGL_GrandRoulette", "Grand Roulette Live", "LIVE", "")
            );
        }
        String cid = clientId(ctx);
        String baseUrl = gameBaseUrl(ctx);
        Map<String, String> headers = authHeaders(ctx);
        List<ThirdGameCatalogItem> items = new ArrayList<>();
        // 合并 SLOTS / FISHING / MICROGAMINGLIVE 三个通道
        items.addAll(fetchGamesByChannel(baseUrl, cid, "SLOTS", "SLOT", headers, ctx));
        items.addAll(fetchGamesByChannel(baseUrl, cid, "FISHING", "FISHING", headers, ctx));
        items.addAll(fetchGamesByChannel(baseUrl, cid, "MICROGAMINGLIVE", "LIVE", headers, ctx));
        return items;
    }

    private List<ThirdGameCatalogItem> fetchGamesByChannel(String baseUrl,
                                                             String cid,
                                                             String channelCode,
                                                             String categoryCode,
                                                             Map<String, String> headers,
                                                             TransferContext ctx) {
        String url = baseUrl + "/api/v1/agents/" + encodeUrl(cid) + "/games?channelCode=" + encodeUrl(channelCode);
        ThirdHttpResponse resp = httpClient.get(url, headers, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        List<ThirdGameCatalogItem> list = new ArrayList<>();
        if (root == null || !root.isArray()) {
            return list;
        }
        for (JsonNode game : root) {
            String gameCode = textOrDefault(game, "gameCode", "");
            if (!StringUtils.hasText(gameCode)) {
                continue;
            }
            String name = textOrDefault(game, "gameName", gameCode);
            JsonNode translations = game.path("translatedGameName");
            if (translations.isArray()) {
                for (JsonNode t : translations) {
                    if ("zh-cn".equalsIgnoreCase(textOrDefault(t, "code", ""))) {
                        String zh = textOrDefault(t, "value", "");
                        if (StringUtils.hasText(zh)) {
                            name = zh;
                        }
                        break;
                    }
                }
            }
            String coverUrl = textOrDefault(game, "gameAssetsUrl", "");
            list.add(buildCatalogItem(gameCode, name, categoryCode, coverUrl));
        }
        return list;
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        String cid = clientId(ctx);
        int limit = ctx.extInt("orderPageSize", DEFAULT_BET_LIMIT);
        StringBuilder urlBuilder = new StringBuilder(apiBaseUrl(ctx))
                .append("/api/v1/agents/").append(encodeUrl(cid))
                .append("/Bets?limit=").append(limit)
                .append("&Channel=true");
        // 若传入游标不是 ISO 时间戳，则作为 MG startingAfter 游标使用
        if (StringUtils.hasText(cursor) && !cursor.contains(":")) {
            urlBuilder.append("&startingAfter=").append(encodeUrl(cursor.trim()));
        }
        ThirdHttpResponse resp = httpClient.get(urlBuilder.toString(), authHeaders(ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        List<ThirdGameOrderItem> orders = new ArrayList<>();
        if (root == null || !root.isArray()) {
            return orders;
        }
        for (JsonNode n : root) {
            String betStatus = textOrDefault(n, "betStatus", "");
            if ("Cancelled".equalsIgnoreCase(betStatus)) {
                continue;
            }
            String channel = textOrDefault(n, "channel", "").toUpperCase(Locale.ROOT);
            if (!SUPPORTED_CHANNELS.contains(channel)) {
                continue;
            }
            Long userId = ctx.extractUserId(textOrDefault(n, "playerId", ""));
            if (userId == null) {
                continue;
            }
            String betUid = textOrDefault(n, "betUID", "");
            if (!StringUtils.hasText(betUid)) {
                continue;
            }
            String gameCode = textOrDefault(n, "gameCode", "UNKNOWN");
            BigDecimal bet = decimalOrZero(n, "betAmount").abs();
            BigDecimal payout = decimalOrZero(n, "payoutAmount").max(BigDecimal.ZERO);
            orders.add(ThirdGameOrderItem.builder()
                    .roundOrderNo("MG_" + betUid)
                    .externalRoundId(betUid)
                    .externalTxId(betUid)
                    .userId(userId)
                    .gameCode(normalizeGameCode(gameCode))
                    .betAmount(bet)
                    .validBetAmount(bet)
                    .winAmount(payout)
                    .outcome(payout.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE")
                    .currency(ctx.currency())
                    .betTime(parseEpochOrIso(n.get("createdDateUTC"), end))
                    .settleTime(parseEpochOrIso(n.get("gameEndTimeUTC"), end))
                    .rawPayload(n.toString())
                    .build());
        }
        return orders;
    }
}
