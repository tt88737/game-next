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
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JDB 厂商 Transfer 适配器（对齐旧版 JDBStrategy.java：AES-128-CBC 加密 x 参数，零硬编码密钥/IV/DC）。
 */
@Slf4j
@Component
public class JdbTransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "JDB";
    private static final DateTimeFormatter JDB_TIME_FMT = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm':00'");

    public JdbTransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    /**
     * JDB 标准 AES-128-CBC/NoPadding（ZeroPadding）+ URL-Safe Base64 加密 x 参数。
     */
    public static String encryptPayload(String plainJson, String key, String iv) {
        return aesCbcEncryptBase64Url(plainJson, key, iv);
    }

    public static String decryptPayload(String cipherText, String key, String iv) {
        return aesCbcDecryptBase64Url(cipherText, key, iv);
    }

    private String resolveDc(TransferContext ctx) {
        String custom = ctx.extStringFirst("dc", "DC");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.appId(), "dc");
    }

    private String resolveParent(TransferContext ctx) {
        String custom = ctx.extStringFirst("parent", "merchantCode");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.merchantCode(), "parent/merchantCode");
    }

    private String resolveKey(TransferContext ctx) {
        String custom = ctx.extStringFirst("key", "aesKey");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.apiSecret(), "key/apiSecret");
    }

    private String resolveIv(TransferContext ctx) {
        String custom = ctx.extStringFirst("iv", "aesIv");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.callbackSecret(), "iv/callbackSecret");
    }

    private Map<String, Object> basePayload(TransferContext ctx, String action) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("action", action);
        payload.put("parent", resolveParent(ctx));
        payload.put("ts", Instant.now().toEpochMilli());
        return payload;
    }

    private ThirdHttpResponse postEncrypted(TransferContext ctx, String baseUrl, Map<String, Object> payload) {
        String dc = resolveDc(ctx);
        String key = resolveKey(ctx);
        String iv = resolveIv(ctx);
        String json = toJsonQuietly(payload);
        String encrypted = encryptPayload(json, key, iv);
        String url = baseUrl + "?dc=" + encodeUrl(dc) + "&x=" + encrypted;
        return httpClient.postForm(url, Map.of(), Map.of(), parseProxy(ctx));
    }

    @Override
    public boolean registerPlayer(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return true;
        }
        String playerId = resolvePlayerId(ctx, userId);
        Map<String, Object> payload = basePayload(ctx, "12");
        payload.put("uid", playerId);
        payload.put("name", playerId);
        payload.put("lang", ctx.lang());
        payload.put("gType", "0");
        payload.put("mType", "8001");
        ThirdHttpResponse resp = postEncrypted(ctx, ctx.requireApiGateway(), payload);
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return false;
        }
        String status = root.path("status").asText("");
        return "0000".equals(status) || "7602".equals(status);
    }

    @Override
    public BigDecimal getBalance(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return dryRunBalance(ctx);
        }
        Map<String, Object> payload = basePayload(ctx, "68");
        payload.put("uidList", List.of(resolvePlayerId(ctx, userId)));
        ThirdHttpResponse resp = postEncrypted(ctx, ctx.requireApiGateway(), payload);
        JsonNode root = parseJson(resp.body());
        if (root == null || !"0000".equals(root.path("status").asText(""))) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        JsonNode data = root.path("data");
        if (!data.isArray() || data.isEmpty()) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return decimalOrZero(data.get(0), "balance");
    }

    @Override
    public TransferResult deposit(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "IN");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo);
    }

    @Override
    public TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "OUT");
        }
        return performTransfer(ctx, userId, amount.abs().negate(), orderNo);
    }

    private TransferResult performTransfer(TransferContext ctx, Long userId, BigDecimal signedAmount, String orderNo) {
        Map<String, Object> payload = basePayload(ctx, "19");
        payload.put("serialNo", orderNo);
        payload.put("uid", resolvePlayerId(ctx, userId));
        payload.put("amount", signedAmount.setScale(4, RoundingMode.HALF_UP));

        BigDecimal absAmount = signedAmount.abs();
        ThirdHttpResponse resp = postEncrypted(ctx, ctx.requireApiGateway(), payload);
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", absAmount, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", absAmount, "响应无法解析", resp.body());
        }
        String status = root.path("status").asText("");
        if (!"0000".equals(status)) {
            return TransferResult.fail(orderNo, absAmount, root.path("err_text").asText("status=" + status), resp.body());
        }
        return TransferResult.ok(orderNo, orderNo, absAmount, "OK", resp.body());
    }

    @Override
    public TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, BigDecimal.ZERO, "CHECK");
        }
        Map<String, Object> payload = basePayload(ctx, "55");
        payload.put("serialNo", orderNo);
        ThirdHttpResponse resp = postEncrypted(ctx, ctx.requireApiGateway(), payload);
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, "查单响应为空", resp.body());
        }
        String status = root.path("status").asText("");
        if ("0000".equals(status)) {
            return TransferResult.ok(orderNo, orderNo, BigDecimal.ZERO, "OK", resp.body());
        }
        return TransferResult.fail(orderNo, BigDecimal.ZERO, root.path("err_text").asText("status=" + status), resp.body());
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        String playerId = resolvePlayerId(ctx, userId);
        Map<String, Object> payload = basePayload(ctx, "11");
        payload.put("uid", playerId);
        payload.put("name", playerId);
        payload.put("lang", ctx.lang());
        payload.put("gType", "0");
        payload.put("mType", stripProviderPrefix(gameCode));
        ThirdHttpResponse resp = postEncrypted(ctx, ctx.requireApiGateway(), payload);
        JsonNode root = parseJson(resp.body());
        if (root == null || !"0000".equals(root.path("status").asText(""))) {
            return "";
        }
        return root.path("path").asText("");
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("8001", "Birds Party", "SLOT", ""),
                    buildCatalogItem("14025", "Lucky Diamond", "SLOT", ""),
                    buildCatalogItem("7001", "Dragon Fishing", "FISHING", "")
            );
        }
        String baseUrl = StringUtils.hasText(ctx.gameUrl()) ? ctx.gameUrl() : ctx.requireApiGateway();
        Map<String, Object> payload = basePayload(ctx, "49");
        payload.put("serialNo", String.valueOf(Instant.now().toEpochMilli()));
        payload.put("lang", ctx.lang());
        ThirdHttpResponse resp = postEncrypted(ctx, baseUrl, payload);
        JsonNode root = parseJson(resp.body());
        List<ThirdGameCatalogItem> items = new ArrayList<>();
        if (root == null || !"0000".equals(root.path("status").asText(""))) {
            return items;
        }
        JsonNode data = root.path("data");
        if (!data.isArray()) {
            return items;
        }
        for (JsonNode group : data) {
            int gType = group.path("gType").asInt(-1);
            if (gType != 0 && gType != 7) {
                continue;
            }
            String category = gType == 7 ? "FISHING" : "SLOT";
            JsonNode games = group.path("list");
            if (!games.isArray()) {
                continue;
            }
            for (JsonNode game : games) {
                String mType = textOrDefault(game, "mType", "");
                if (!StringUtils.hasText(mType)) {
                    continue;
                }
                items.add(buildCatalogItem(mType, textOrDefault(game, "name", mType), category, textOrDefault(game, "img", "")));
            }
        }
        return items;
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        int offsetHours = ctx.extInt("offsetHours", 0);
        Map<String, Object> payload = basePayload(ctx, "29");
        payload.put("starttime", start.plusHours(offsetHours).minusMinutes(3).format(JDB_TIME_FMT));
        payload.put("endtime", end.plusHours(offsetHours).minusMinutes(3).format(JDB_TIME_FMT));
        payload.put("gTypes", List.of(0));

        ThirdHttpResponse resp = postEncrypted(ctx, ctx.requireApiGateway(), payload);
        JsonNode root = parseJson(resp.body());
        List<ThirdGameOrderItem> orders = new ArrayList<>();
        if (root == null || !"0000".equals(root.path("status").asText(""))) {
            return orders;
        }
        JsonNode data = root.path("data");
        if (!data.isArray()) {
            return orders;
        }
        for (JsonNode n : data) {
            Long userId = ctx.extractUserId(textOrDefault(n, "playerId", ""));
            if (userId == null) {
                continue;
            }
            String historyId = textOrDefault(n, "historyId", "");
            if (!StringUtils.hasText(historyId)) {
                continue;
            }
            BigDecimal bet = decimalOrZero(n, "bet").abs();
            BigDecimal win = decimalOrZero(n, "win").max(BigDecimal.ZERO);
            String mtype = textOrDefault(n, "mtype", "UNKNOWN");
            orders.add(ThirdGameOrderItem.builder()
                    .roundOrderNo("JDB_" + historyId)
                    .externalRoundId(historyId)
                    .externalTxId(historyId)
                    .userId(userId)
                    .gameCode(normalizeGameCode(mtype))
                    .betAmount(bet)
                    .validBetAmount(bet)
                    .winAmount(win)
                    .outcome(win.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE")
                    .currency(ctx.currency())
                    .betTime(parseEpochOrIso(n.get("gameDate"), end))
                    .settleTime(parseEpochOrIso(n.get("lastModifyTime"), end))
                    .rawPayload(n.toString())
                    .build());
        }
        return orders;
    }
}
