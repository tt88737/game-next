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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * KingMidas 棋牌/休闲厂商 Transfer 适配器（对齐旧版 KingMidasStrategy.java：X-QM-ClientId / X-QM-ClientSecret 请求头鉴权）。
 * 彻底移除旧版硬编码 CLIENT_ID / CLIENT_SECRET 常量及 HttpServletRequest 强依赖，并修复 istestplayer 硬编码 true 隐患。
 */
@Slf4j
@Component
public class KingMidasTransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "KING_MIDAS";
    private static final DateTimeFormatter KM_ISO_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    public KingMidasTransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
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

    private String gpCode(TransferContext ctx) {
        return ctx.extString("gpCode", "KMQM");
    }

    private int betLimitId(TransferContext ctx) {
        return ctx.extInt("betLimitId", 1);
    }

    private int platformType(TransferContext ctx) {
        return ctx.extInt("platformType", 1);
    }

    private boolean isTestPlayer(TransferContext ctx) {
        return ctx.extBoolean("isTestPlayer", false);
    }

    private Map<String, String> commonHeaders(TransferContext ctx) {
        return Map.of(
                "X-QM-ClientId", clientId(ctx),
                "X-QM-ClientSecret", clientSecret(ctx)
        );
    }

    private String authorizeForToken(TransferContext ctx, Long userId) {
        String playerId = resolvePlayerId(ctx, userId);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ipaddress", ctx.extString("defaultClientIp", "0.0.0.0"));
        body.put("username", playerId);
        body.put("userid", playerId);
        body.put("lang", ctx.lang());
        body.put("cur", ctx.currency());
        body.put("betlimitid", betLimitId(ctx));
        body.put("istestplayer", isTestPlayer(ctx));
        body.put("platformtype", platformType(ctx));

        String url = ctx.requireApiGateway() + "/api/player/authorize";
        ThirdHttpResponse resp = httpClient.postJson(url, commonHeaders(ctx), body, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        return root == null ? "" : textOrDefault(root, "authtoken", "");
    }

    @Override
    public boolean registerPlayer(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return true;
        }
        return StringUtils.hasText(authorizeForToken(ctx, userId));
    }

    @Override
    public BigDecimal getBalance(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return dryRunBalance(ctx);
        }
        String url = ctx.requireApiGateway() + "/api/player/balance?userid="
                + encodeUrl(resolvePlayerId(ctx, userId))
                + "&cur=" + encodeUrl(ctx.currency());
        ThirdHttpResponse resp = httpClient.get(url, commonHeaders(ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return decimalOrZero(root, "bal");
    }

    @Override
    public TransferResult deposit(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "IN");
        }
        return executeWallet(ctx, userId, amount.abs(), orderNo, "/api/wallet/credit");
    }

    @Override
    public TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "OUT");
        }
        return executeWallet(ctx, userId, amount.abs(), orderNo, "/api/wallet/debit");
    }

    private TransferResult executeWallet(TransferContext ctx, Long userId, BigDecimal amount, String orderNo, String path) {
        BigDecimal scaled = amount.setScale(2, RoundingMode.DOWN);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userid", resolvePlayerId(ctx, userId));
        body.put("amt", scaled.toPlainString());
        body.put("cur", ctx.currency());
        body.put("txid", orderNo);

        String url = ctx.requireApiGateway() + path;
        ThirdHttpResponse resp = httpClient.postJson(url, commonHeaders(ctx), body, parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", scaled, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", scaled, "KingMidas 转账响应解析失败", resp.body());
        }
        String txId = textOrDefault(root, "txid", "");
        if (!StringUtils.hasText(txId)) {
            String err = textOrDefault(root, "errdesc", textOrDefault(root, "err", "未返回 txid"));
            return TransferResult.fail(orderNo, scaled, err, resp.body());
        }
        return TransferResult.ok(orderNo, txId, scaled, "OK", resp.body());
    }

    @Override
    public TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, BigDecimal.ZERO, "CHECK");
        }
        String url = ctx.requireApiGateway() + "/api/wallet/transaction/" + encodeUrl(orderNo);
        ThirdHttpResponse resp = httpClient.get(url, commonHeaders(ctx), parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, orderNo, BigDecimal.ZERO, resp.error(), resp.body());
        }
        if (resp.statusCode() == 404) {
            return TransferResult.fail(orderNo, BigDecimal.ZERO, "交易不存在", resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, orderNo, BigDecimal.ZERO, "KingMidas 查单响应解析失败", resp.body());
        }
        if (root.hasNonNull("err")) {
            return TransferResult.fail(orderNo, BigDecimal.ZERO, textOrDefault(root, "errdesc", root.path("err").asText()), resp.body());
        }
        String txId = textOrDefault(root, "txid", orderNo);
        if (StringUtils.hasText(txId) && resp.statusCode() >= 200 && resp.statusCode() < 300) {
            return TransferResult.ok(orderNo, txId, BigDecimal.ZERO, "OK", resp.body());
        }
        return TransferResult.pending(orderNo, txId, BigDecimal.ZERO, "HTTP " + resp.statusCode(), resp.body());
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        String token = authorizeForToken(ctx, userId);
        if (!StringUtils.hasText(token)) {
            return "";
        }
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("gpcode", gpCode(ctx));
        query.put("gcode", stripProviderPrefix(gameCode));
        query.put("token", token);
        query.put("lang", ctx.extString("gameLang", "en-US"));
        String baseUrl = StringUtils.hasText(ctx.extStringFirst("loginUrl", "launchUrl"))
                ? trimTrailingSlash(ctx.extStringFirst("loginUrl", "launchUrl"))
                : ctx.gameUrl();
        return baseUrl + "/gamelauncher?" + buildEncodedQueryString(query);
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("ANDAR_BAHAR", "Andar Bahar", "CHESS", ""),
                    buildCatalogItem("TEEN_PATTI", "Teen Patti", "CHESS", ""),
                    buildCatalogItem("SIC_BO", "Sic Bo", "CHESS", "")
            );
        }
        String lang = ctx.extString("gameLang", "en-US");
        String url = ctx.gameUrl() + "/api/games?lang=" + encodeUrl(lang) + "&platformtype=" + platformType(ctx);
        ThirdHttpResponse resp = httpClient.get(url, commonHeaders(ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        List<ThirdGameCatalogItem> items = new ArrayList<>();
        if (root == null || root.has("err")) {
            return items;
        }
        JsonNode games = root.path("games");
        if (!games.isArray()) {
            return items;
        }
        for (JsonNode game : games) {
            String code = textOrDefault(game, "code", "");
            if (!StringUtils.hasText(code)) {
                continue;
            }
            String name = textOrDefault(game, "name", code);
            String iconUrl = textOrDefault(game, "iconurl", "");
            items.add(buildCatalogItem(code, name, "CHESS", iconUrl));
        }
        return items;
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        String startStr = start.atOffset(ZoneOffset.UTC).format(KM_ISO_FMT);
        String endStr = end.atOffset(ZoneOffset.UTC).format(KM_ISO_FMT);
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("startdate", startStr);
        query.put("enddate", endStr);
        query.put("includetestplayers", isTestPlayer(ctx));
        query.put("issettled", true);

        String baseUrl = StringUtils.hasText(ctx.recordUrl()) ? ctx.recordUrl() : ctx.requireApiGateway();
        String url = baseUrl + "/api/history/rounds?" + buildEncodedQueryString(query);
        ThirdHttpResponse resp = httpClient.get(url, commonHeaders(ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        List<ThirdGameOrderItem> orders = new ArrayList<>();
        if (root == null) {
            return orders;
        }
        JsonNode rounds = root.path("rounds");
        if (!rounds.isArray()) {
            return orders;
        }
        for (JsonNode n : rounds) {
            Long userId = ctx.extractUserId(textOrDefault(n, "userid", ""));
            if (userId == null) {
                continue;
            }
            String id = textOrDefault(n, "id", "");
            if (!StringUtils.hasText(id)) {
                continue;
            }
            String gameCode = textOrDefault(n, "gcode", "UNKNOWN");
            String externalId = textOrDefault(n, "externalid", id);
            BigDecimal bet = decimalOrZero(n, "riskamt").abs();
            BigDecimal win = decimalOrZero(n, "winamt").max(BigDecimal.ZERO);

            orders.add(ThirdGameOrderItem.builder()
                    .roundOrderNo("KM_" + id)
                    .externalRoundId(externalId)
                    .externalTxId(id)
                    .userId(userId)
                    .gameCode(normalizeGameCode(gameCode))
                    .betAmount(bet)
                    .validBetAmount(bet)
                    .winAmount(win)
                    .outcome(win.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE")
                    .currency(ctx.currency())
                    .betTime(parseEpochOrIso(n.get("start"), end))
                    .settleTime(parseEpochOrIso(n.get("end"), end))
                    .rawPayload(n.toString())
                    .build());
        }
        return orders;
    }
}
