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
 * EVO 真人视讯 Transfer 适配器（对齐旧版 EVOVideoStrategy.java：/api/ecashier RWA/ECR/EDB/TRI + /api/gamehistory/v1/casino/games）。
 */
@Slf4j
@Component
public class EvoTransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "EVO";
    private static final DateTimeFormatter EVO_ISO_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'");

    public EvoTransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    private String ecId(TransferContext ctx) {
        String custom = ctx.extStringFirst("ecId", "casinoKey", "key");
        String fallback = StringUtils.hasText(ctx.appId()) ? ctx.appId() : ctx.merchantCode();
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : fallback, "ecId/appId");
    }

    private String apiToken(TransferContext ctx) {
        String custom = ctx.extStringFirst("apiToken", "token");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.apiSecret(), "apiToken/apiSecret");
    }

    private Map<String, String> basicAuthHeaders(TransferContext ctx) {
        String cred = base64Encode(ecId(ctx) + ":" + apiToken(ctx));
        return Map.of("Authorization", "Basic " + cred);
    }

    @Override
    public boolean registerPlayer(TransferContext ctx, Long userId) {
        // EVO 通过 ECR (createuser=Y) 或 /ua/v1 登录自动建号
        return true;
    }

    @Override
    public BigDecimal getBalance(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return dryRunBalance(ctx);
        }
        String url = ctx.requireApiGateway()
                + "/api/ecashier?cCode=RWA&ecID=" + encodeUrl(ecId(ctx))
                + "&euID=" + encodeUrl(resolvePlayerId(ctx, userId))
                + "&output=1";
        ThirdHttpResponse resp = httpClient.get(url, Map.of(), parseProxy(ctx));
        String bal = parseXmlTag(resp.body(), "abalance");
        if (!StringUtils.hasText(bal)) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        try {
            return new BigDecimal(bal).setScale(4, RoundingMode.HALF_UP);
        } catch (NumberFormatException ignored) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
    }

    @Override
    public TransferResult deposit(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "IN");
        }
        BigDecimal abs = amount.abs().setScale(4, RoundingMode.HALF_UP);
        String url = ctx.requireApiGateway()
                + "/api/ecashier?cCode=ECR&ecID=" + encodeUrl(ecId(ctx))
                + "&euID=" + encodeUrl(resolvePlayerId(ctx, userId))
                + "&amount=" + encodeUrl(abs.toPlainString())
                + "&eTransID=" + encodeUrl(orderNo)
                + "&createuser=Y&output=1";
        return executeCashier(url, orderNo, abs, ctx);
    }

    @Override
    public TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "OUT");
        }
        BigDecimal abs = amount.abs().setScale(4, RoundingMode.HALF_UP);
        String url = ctx.requireApiGateway()
                + "/api/ecashier?cCode=EDB&ecID=" + encodeUrl(ecId(ctx))
                + "&euID=" + encodeUrl(resolvePlayerId(ctx, userId))
                + "&amount=" + encodeUrl(abs.toPlainString())
                + "&eTransID=" + encodeUrl(orderNo)
                + "&output=1";
        return executeCashier(url, orderNo, abs, ctx);
    }

    private TransferResult executeCashier(String url, String orderNo, BigDecimal amount, TransferContext ctx) {
        ThirdHttpResponse resp = httpClient.get(url, Map.of(), parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", amount, resp.error(), resp.body());
        }
        String result = parseXmlTag(resp.body(), "result");
        if ("Y".equalsIgnoreCase(result)) {
            String transId = parseXmlTag(resp.body(), "etransid");
            return TransferResult.ok(orderNo, StringUtils.hasText(transId) ? transId : orderNo, amount, "OK", resp.body());
        }
        String err = parseXmlTag(resp.body(), "errormsg");
        return TransferResult.fail(orderNo, amount, StringUtils.hasText(err) ? err : "result=" + result, resp.body());
    }

    @Override
    public TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, BigDecimal.ZERO, "CHECK");
        }
        String url = ctx.requireApiGateway()
                + "/api/ecashier?cCode=TRI&ecID=" + encodeUrl(ecId(ctx))
                + "&euID=" + encodeUrl(resolvePlayerId(ctx, userId))
                + "&output=1&eTransID=" + encodeUrl(orderNo);
        ThirdHttpResponse resp = httpClient.get(url, Map.of(), parseProxy(ctx));
        String result = parseXmlTag(resp.body(), "result");
        if ("Y".equalsIgnoreCase(result)) {
            return TransferResult.ok(orderNo, orderNo, BigDecimal.ZERO, "OK", resp.body());
        }
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, resp.error(), resp.body());
        }
        return TransferResult.fail(orderNo, BigDecimal.ZERO, "result=" + result, resp.body());
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        String playerId = resolvePlayerId(ctx, userId);
        String url = ctx.requireApiGateway() + "/ua/v1/" + encodeUrl(ecId(ctx)) + "/" + encodeUrl(apiToken(ctx));

        Map<String, Object> session = new LinkedHashMap<>();
        session.put("id", playerId);
        session.put("ip", "0.0.0.0");

        Map<String, Object> player = new LinkedHashMap<>();
        player.put("id", playerId);
        player.put("update", true);
        player.put("firstName", playerId);
        player.put("lastName", playerId);
        player.put("country", ctx.extString("country", "BR"));
        player.put("currency", ctx.currency());
        player.put("language", ctx.lang());
        player.put("session", session);

        Map<String, Object> config = new LinkedHashMap<>();
        String tableId = stripProviderPrefix(gameCode);
        if (StringUtils.hasText(tableId) && !"0".equals(tableId) && !"LOBBY".equalsIgnoreCase(tableId)) {
            config.put("game", Map.of("table", Map.of("id", tableId)));
        }
        config.put("channel", Map.of("wrapped", false));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("uuid", playerId + "_" + System.currentTimeMillis());
        body.put("player", player);
        body.put("config", config);

        ThirdHttpResponse resp = httpClient.postJson(url, Map.of(), body, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        return root == null ? "" : root.path("entry").asText("");
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("CRAZYTIME0000001", "Crazy Time", "SLOT", ""),
                    buildCatalogItem("LIGHTNINGROULETT", "Lightning Roulette", "SLOT", ""),
                    buildCatalogItem("LOBBY", "Evolution Live Lobby", "SLOT", "")
            );
        }
        String baseUrl = StringUtils.hasText(ctx.gameUrl()) ? ctx.gameUrl() : ctx.requireApiGateway();
        String url = baseUrl + "/api/lobby/v1/" + encodeUrl(ecId(ctx)) + "/tablelist";
        ThirdHttpResponse resp = httpClient.get(url, basicAuthHeaders(ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        List<ThirdGameCatalogItem> items = new ArrayList<>();
        if (root == null) {
            return items;
        }
        JsonNode data = root.path("data");
        if (!data.isArray()) {
            return items;
        }
        for (JsonNode table : data) {
            String tableId = textOrDefault(table, "Table ID", "");
            if (!StringUtils.hasText(tableId)) {
                continue;
            }
            String tableName = textOrDefault(table, "Table Name", tableId);
            items.add(buildCatalogItem(tableId, tableName, "LIVE", ""));
        }
        return items;
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        String baseUrl = StringUtils.hasText(ctx.recordUrl()) ? ctx.recordUrl() : ctx.requireApiGateway();
        String startIso = start.atOffset(ZoneOffset.UTC).format(EVO_ISO_FMT);
        String endIso = end.atOffset(ZoneOffset.UTC).format(EVO_ISO_FMT);
        String url = baseUrl + "/api/gamehistory/v1/casino/games?startDate=" + encodeUrl(startIso) + "&endDate=" + encodeUrl(endIso);

        ThirdHttpResponse resp = httpClient.get(url, basicAuthHeaders(ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        List<ThirdGameOrderItem> orders = new ArrayList<>();
        if (root == null || !StringUtils.hasText(root.path("uuid").asText(""))) {
            return orders;
        }
        JsonNode data = root.path("data");
        if (!data.isArray()) {
            return orders;
        }
        for (JsonNode group : data) {
            JsonNode games = group.path("games");
            if (!games.isArray()) {
                continue;
            }
            for (JsonNode game : games) {
                if (!"Resolved".equalsIgnoreCase(textOrDefault(game, "status", ""))) {
                    continue;
                }
                String roundId = textOrDefault(game, "id", "");
                String tableId = game.path("table").path("id").asText("LOBBY");
                LocalDateTime betTime = parseEpochOrIso(game.get("startedAt"), end);
                LocalDateTime settleTime = parseEpochOrIso(game.get("settledAt"), end);
                JsonNode participants = game.path("participants");
                if (!participants.isArray()) {
                    continue;
                }
                for (JsonNode p : participants) {
                    Long userId = ctx.extractUserId(textOrDefault(p, "playerId", ""));
                    if (userId == null) {
                        continue;
                    }
                    BigDecimal totalBet = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
                    BigDecimal totalWin = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
                    String lastTxId = roundId;
                    JsonNode bets = p.path("bets");
                    if (bets.isArray()) {
                        for (JsonNode b : bets) {
                            totalBet = totalBet.add(decimalOrZero(b, "stake").abs());
                            totalWin = totalWin.add(decimalOrZero(b, "payout").max(BigDecimal.ZERO));
                            String txId = textOrDefault(b, "transactionId", "");
                            if (StringUtils.hasText(txId)) {
                                lastTxId = txId;
                            }
                        }
                    }
                    String orderKey = "EVO_" + roundId + "_" + userId;
                    orders.add(ThirdGameOrderItem.builder()
                            .roundOrderNo(orderKey)
                            .externalRoundId(roundId)
                            .externalTxId(lastTxId)
                            .userId(userId)
                            .gameCode(normalizeGameCode(tableId))
                            .betAmount(totalBet)
                            .validBetAmount(totalBet)
                            .winAmount(totalWin)
                            .outcome(totalWin.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE")
                            .currency(ctx.currency())
                            .betTime(betTime)
                            .settleTime(settleTime)
                            .rawPayload(p.toString())
                            .build());
                }
            }
        }
        return orders;
    }
}
