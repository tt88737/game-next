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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CQ9 厂商 Transfer 适配器（对齐旧版 CQ9Strategy.java：/gameboy/player/... Bearer Token）。
 */
@Slf4j
@Component
public class Cq9TransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "CQ9";
    private static final DateTimeFormatter CQ9_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'-04:00'");

    public Cq9TransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    private Map<String, String> authHeaders(TransferContext ctx) {
        String custom = ctx.extStringFirst("token", "Token", "apiToken");
        String token = requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.apiSecret(), "token/apiSecret");
        return Map.of("Authorization", token);
    }

    private String playerPassword(String playerId) {
        return sha256Hex(PROVIDER_CODE + ":" + playerId).substring(0, 16);
    }

    @Override
    public boolean registerPlayer(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return true;
        }
        String playerId = resolvePlayerId(ctx, userId);
        String url = ctx.requireApiGateway() + "/gameboy/player";
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("account", playerId);
        form.put("password", playerPassword(playerId));
        form.put("nickname", playerId);
        ThirdHttpResponse resp = httpClient.postForm(url, authHeaders(ctx), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return false;
        }
        int code = root.path("status").path("code").asInt(-1);
        return code == 0 || code == 6;
    }

    @Override
    public BigDecimal getBalance(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return dryRunBalance(ctx);
        }
        String url = ctx.requireApiGateway() + "/gameboy/player/balance/" + encodeUrl(resolvePlayerId(ctx, userId));
        ThirdHttpResponse resp = httpClient.get(url, authHeaders(ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || root.path("status").path("code").asInt(-1) != 0) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return decimalOrZero(root.path("data"), "balance");
    }

    @Override
    public TransferResult deposit(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "IN");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, "/gameboy/player/deposit");
    }

    @Override
    public TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "OUT");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, "/gameboy/player/withdraw");
    }

    private TransferResult performTransfer(TransferContext ctx, Long userId, BigDecimal amount, String orderNo, String path) {
        String url = ctx.requireApiGateway() + path;
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("account", resolvePlayerId(ctx, userId));
        form.put("mtcode", orderNo);
        form.put("amount", amount.setScale(4, RoundingMode.HALF_UP).toPlainString());

        ThirdHttpResponse resp = httpClient.postForm(url, authHeaders(ctx), form, parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", amount, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", amount, "响应无法解析", resp.body());
        }
        int code = root.path("status").path("code").asInt(-1);
        if (code != 0) {
            return TransferResult.fail(orderNo, amount, root.path("status").path("message").asText("code=" + code), resp.body());
        }
        return TransferResult.ok(orderNo, orderNo, amount, "OK", resp.body());
    }

    @Override
    public TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, BigDecimal.ZERO, "CHECK");
        }
        String url = ctx.requireApiGateway() + "/gameboy/transaction/record/" + encodeUrl(orderNo);
        ThirdHttpResponse resp = httpClient.get(url, authHeaders(ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, "查单响应为空", resp.body());
        }
        int code = root.path("status").path("code").asInt(-1);
        String msg = root.path("status").path("message").asText(root.path("message").asText(""));
        if (code == 0) {
            return TransferResult.ok(orderNo, orderNo, BigDecimal.ZERO, msg, resp.body());
        }
        if ("pending".equalsIgnoreCase(msg)) {
            return TransferResult.pending(orderNo, orderNo, BigDecimal.ZERO, msg, resp.body());
        }
        return TransferResult.fail(orderNo, BigDecimal.ZERO, msg, resp.body());
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        String playerId = resolvePlayerId(ctx, userId);
        Map<String, String> headers = authHeaders(ctx);
        String loginUrl = ctx.requireApiGateway() + "/gameboy/player/login";
        Map<String, Object> loginForm = new LinkedHashMap<>();
        loginForm.put("account", playerId);
        loginForm.put("password", playerPassword(playerId));
        ThirdHttpResponse loginResp = httpClient.postForm(loginUrl, headers, loginForm, parseProxy(ctx));
        JsonNode loginRoot = parseJson(loginResp.body());
        if (loginRoot == null || loginRoot.path("status").path("code").asInt(-1) != 0) {
            return "";
        }
        String userToken = loginRoot.path("data").path("usertoken").asText("");
        if (!StringUtils.hasText(userToken)) {
            return "";
        }

        String linkUrl = ctx.requireApiGateway() + "/gameboy/player/gamelink";
        Map<String, Object> linkForm = new LinkedHashMap<>();
        linkForm.put("usertoken", userToken);
        linkForm.put("gamehall", ctx.extString("gamehall", "cq9"));
        linkForm.put("gamecode", stripProviderPrefix(gameCode));
        linkForm.put("gameplat", "H5".equalsIgnoreCase(device) ? "mobile" : "web");
        linkForm.put("lang", ctx.lang());
        ThirdHttpResponse linkResp = httpClient.postForm(linkUrl, headers, linkForm, parseProxy(ctx));
        JsonNode linkRoot = parseJson(linkResp.body());
        if (linkRoot == null || linkRoot.path("status").path("code").asInt(-1) != 0) {
            return "";
        }
        return linkRoot.path("data").path("url").asText("");
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("AB3", "Good Fortune", "SLOT", ""),
                    buildCatalogItem("7", "Rave Jump", "SLOT", ""),
                    buildCatalogItem("AT01", "Oneshot Fishing", "FISHING", "")
            );
        }
        String baseUrl = StringUtils.hasText(ctx.gameUrl()) ? ctx.gameUrl() : ctx.requireApiGateway();
        String url = baseUrl + "/gameboy/game/list/" + encodeUrl(ctx.extString("gamehall", "cq9"));
        ThirdHttpResponse resp = httpClient.get(url, authHeaders(ctx), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        List<ThirdGameCatalogItem> items = new ArrayList<>();
        if (root == null || root.path("status").path("code").asInt(-1) != 0) {
            return items;
        }
        JsonNode data = root.path("data");
        if (!data.isArray()) {
            return items;
        }
        for (JsonNode game : data) {
            boolean status = game.path("status").asBoolean(false);
            boolean maintain = game.path("maintain").asBoolean(false);
            if (!status || maintain) {
                continue;
            }
            String gameType = textOrDefault(game, "gametype", "slot").toLowerCase();
            if (!"slot".equals(gameType) && !"fish".equals(gameType)) {
                continue;
            }
            String gameCode = textOrDefault(game, "gamecode", "");
            if (!StringUtils.hasText(gameCode)) {
                continue;
            }
            String name = gameCode;
            JsonNode nameSet = game.path("nameset");
            if (nameSet.isArray()) {
                for (JsonNode ns : nameSet) {
                    if ("en".equalsIgnoreCase(ns.path("lang").asText())) {
                        name = ns.path("name").asText(name);
                        break;
                    }
                    if ("zh-cn".equalsIgnoreCase(ns.path("lang").asText())) {
                        name = ns.path("name").asText(name);
                    }
                }
            }
            String category = "fish".equals(gameType) ? "FISHING" : "SLOT";
            items.add(buildCatalogItem(gameCode, name, category, ""));
        }
        return items;
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        String url = ctx.requireApiGateway() + "/gameboy/order/view";
        String startStr = start.minusHours(4).format(CQ9_TIME_FMT);
        String endStr = end.minusHours(4).format(CQ9_TIME_FMT);
        String gameType = ctx.extString("gametype", "slot");
        Map<String, String> headers = authHeaders(ctx);

        List<ThirdGameOrderItem> orders = new ArrayList<>();
        int page = 1;
        while (true) {
            Map<String, Object> query = new LinkedHashMap<>();
            query.put("starttime", startStr);
            query.put("endtime", endStr);
            query.put("pagesize", 1000);
            query.put("gametype", gameType);
            query.put("page", page);

            ThirdHttpResponse resp = httpClient.get(url + "?" + buildEncodedQueryString(query), headers, parseProxy(ctx));
            JsonNode root = parseJson(resp.body());
            if (root == null) {
                break;
            }
            int code = root.path("status").path("code").asInt(-1);
            if (code == 8 || code != 0) {
                break;
            }
            JsonNode dataObj = root.path("data");
            JsonNode rows = dataObj.path("Data");
            if (!rows.isArray() || rows.isEmpty()) {
                break;
            }
            for (JsonNode n : rows) {
                if (!"complete".equalsIgnoreCase(textOrDefault(n, "status", ""))) {
                    continue;
                }
                Long userId = ctx.extractUserId(textOrDefault(n, "account", ""));
                if (userId == null) {
                    continue;
                }
                String roundId = textOrDefault(n, "round", "");
                if (!StringUtils.hasText(roundId)) {
                    continue;
                }
                BigDecimal bet = decimalOrZero(n, "bet").abs();
                BigDecimal win = decimalOrZero(n, "win").max(BigDecimal.ZERO);
                String gameCode = textOrDefault(n, "gamecode", "UNKNOWN");
                orders.add(ThirdGameOrderItem.builder()
                        .roundOrderNo("CQ9_" + roundId)
                        .externalRoundId(roundId)
                        .externalTxId(roundId)
                        .userId(userId)
                        .gameCode(normalizeGameCode(gameCode))
                        .betAmount(bet)
                        .validBetAmount(bet)
                        .winAmount(win)
                        .outcome(win.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE")
                        .currency(ctx.currency())
                        .betTime(parseEpochOrIso(n.get("bettime"), end))
                        .settleTime(parseEpochOrIso(n.get("createtime"), end))
                        .rawPayload(n.toString())
                        .build());
            }
            int totalSize = dataObj.path("TotalSize").asInt(0);
            if (page * 1000 >= totalSize) {
                break;
            }
            page++;
        }
        return orders;
    }
}
