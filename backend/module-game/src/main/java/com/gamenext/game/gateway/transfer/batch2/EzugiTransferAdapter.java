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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ezugi 真人视讯 Transfer 适配器（对齐旧版 EzugiStrategy.java：SHA-256 前缀 salt/access 签名）。
 * 彻底移除旧版硬编码 SALT 与 ACCESS 常量，全部从 TransferContext 读取。
 */
@Slf4j
@Component
public class EzugiTransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "EZUGI";
    private static final DateTimeFormatter ORDER_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int DEFAULT_PAGE_LIMIT = 500;

    public EzugiTransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    /**
     * 计算 Ezugi request_token / RequestToken：
     * SHA-256(secretPrefix + k1=v1&k2=v2...)（按 LinkedHashMap 插入顺序拼接，对齐旧版 convertToJsonString2）。
     */
    public static String computeRequestToken(Map<String, ?> orderedParams, String secretPrefix) {
        String prefix = secretPrefix == null ? "" : secretPrefix;
        StringBuilder sb = new StringBuilder(prefix);
        boolean first = true;
        if (orderedParams != null) {
            for (Map.Entry<String, ?> entry : orderedParams.entrySet()) {
                if (!StringUtils.hasText(entry.getKey()) || entry.getValue() == null) {
                    continue;
                }
                if (!first) {
                    sb.append('&');
                }
                first = false;
                sb.append(entry.getKey()).append('=').append(entry.getValue());
            }
        }
        return sha256Hex(sb.toString());
    }

    private String agentId(TransferContext ctx) {
        String custom = ctx.extStringFirst("agentId", "agent_id");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.merchantCode(), "agentId");
    }

    private String agentUsername(TransferContext ctx) {
        String custom = ctx.extStringFirst("userName", "username");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.appId(), "userName");
    }

    private String salt(TransferContext ctx) {
        String custom = ctx.extString("salt");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.apiSecret(), "salt");
    }

    private String access(TransferContext ctx) {
        String custom = ctx.extString("access");
        if (!StringUtils.hasText(custom)) {
            custom = StringUtils.hasText(ctx.callbackSecret()) ? ctx.callbackSecret() : ctx.apiSecret();
        }
        return requireConfig(ctx, custom, "access");
    }

    private String apiId(TransferContext ctx) {
        String custom = ctx.extStringFirst("apiId", "api_id");
        return StringUtils.hasText(custom) ? custom : agentId(ctx);
    }

    private String apiUser(TransferContext ctx) {
        String custom = ctx.extStringFirst("apiUser", "api_user");
        return StringUtils.hasText(custom) ? custom : agentUsername(ctx);
    }

    private String playerPassword(TransferContext ctx, String playerId) {
        String suffix = ctx.extString("playerPasswordSuffix", "_");
        return playerId + suffix;
    }

    private String loginForSessionToken(TransferContext ctx, Long userId) {
        String playerId = resolvePlayerId(ctx, userId);
        Map<String, Object> param = new LinkedHashMap<>();
        param.put("agent_id", agentId(ctx));
        param.put("username", agentUsername(ctx));
        param.put("player_username", playerId);
        param.put("player_password", playerPassword(ctx, playerId));
        param.put("nickname", playerId);
        param.put("session_ip", "127.0.0.1");
        param.put("request_token", computeRequestToken(param, salt(ctx)));

        String url = ctx.requireApiGateway() + "/player/login.php";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), param, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || !"0".equals(textOrDefault(root, "error_code", ""))) {
            return "";
        }
        return root.path("session").path("session_token").asText("");
    }

    @Override
    public boolean registerPlayer(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return true;
        }
        String playerId = resolvePlayerId(ctx, userId);
        Map<String, Object> param = new LinkedHashMap<>();
        param.put("agent_id", agentId(ctx));
        param.put("username", agentUsername(ctx));
        param.put("player_username", playerId);
        param.put("player_password", playerPassword(ctx, playerId));
        param.put("nickname", playerId);
        param.put("session_ip", "127.0.0.1");
        param.put("request_token", computeRequestToken(param, salt(ctx)));

        String url = ctx.requireApiGateway() + "/player/register.php";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), param, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return false;
        }
        String code = textOrDefault(root, "error_code", "");
        if ("0".equals(code)) {
            return true;
        }
        if ("4".equals(code)) {
            String title = root.path("details").path("title").asText("");
            return "User name is taken".equalsIgnoreCase(title);
        }
        return false;
    }

    @Override
    public BigDecimal getBalance(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return dryRunBalance(ctx);
        }
        String sessionToken = loginForSessionToken(ctx, userId);
        if (!StringUtils.hasText(sessionToken)) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        Map<String, Object> param = new LinkedHashMap<>();
        param.put("agent_id", agentId(ctx));
        param.put("username", agentUsername(ctx));
        param.put("session_ip", "127.0.0.1");
        param.put("session_token", sessionToken);
        param.put("request_token", computeRequestToken(param, salt(ctx)));

        String url = ctx.requireApiGateway() + "/player/balance.php?" + buildEncodedQueryString(param);
        ThirdHttpResponse resp = httpClient.get(url, Map.of(), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || !"0".equals(textOrDefault(root, "error_code", ""))) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return decimalOrZero(root, "balance");
    }

    @Override
    public TransferResult deposit(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "IN");
        }
        return executeCashierTransfer(ctx, userId, amount.abs(), orderNo, "/cashier/funds_transfer_to_player.php");
    }

    @Override
    public TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "OUT");
        }
        return executeCashierTransfer(ctx, userId, amount.abs(), orderNo, "/cashier/funds_transfer_from_player.php");
    }

    private TransferResult executeCashierTransfer(TransferContext ctx, Long userId, BigDecimal amount, String orderNo, String path) {
        String sessionToken = loginForSessionToken(ctx, userId);
        if (!StringUtils.hasText(sessionToken)) {
            return TransferResult.fail(orderNo, amount, "Ezugi 登录获取 session_token 失败", "");
        }
        BigDecimal scaled = amount.setScale(4, RoundingMode.HALF_UP);
        Map<String, Object> param = new LinkedHashMap<>();
        param.put("agent_id", agentId(ctx));
        param.put("username", agentUsername(ctx));
        param.put("payment_method", 1);
        param.put("amount", scaled.toPlainString());
        param.put("session_token", sessionToken);
        param.put("request_token", computeRequestToken(param, salt(ctx)));

        String url = ctx.requireApiGateway() + path + "?" + buildEncodedQueryString(param);
        ThirdHttpResponse resp = httpClient.get(url, Map.of(), parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", scaled, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", scaled, "Ezugi 转账响应解析失败", resp.body());
        }
        String code = textOrDefault(root, "error_code", "");
        if (!"0".equals(code)) {
            return TransferResult.fail(orderNo, scaled, textOrDefault(root, "error_message", "error_code=" + code), resp.body());
        }
        String txId = textOrDefault(root, "transaction_id", orderNo);
        return TransferResult.ok(orderNo, txId, scaled, "OK", resp.body());
    }

    @Override
    public TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, BigDecimal.ZERO, "CHECK");
        }
        String playerId = resolvePlayerId(ctx, userId);
        Map<String, Object> param = new LinkedHashMap<>();
        param.put("agent_id", agentId(ctx));
        param.put("username", playerId);
        param.put("request_token", computeRequestToken(param, salt(ctx)));
        param.put("transaction_id", orderNo);

        String url = ctx.requireApiGateway() + "/cashier/get_transaction_status.php?" + buildEncodedQueryString(param);
        ThirdHttpResponse resp = httpClient.get(url, Map.of(), parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, "Ezugi 查单响应解析失败", resp.body());
        }
        String code = textOrDefault(root, "error_code", "");
        if ("0".equals(code)) {
            return TransferResult.ok(orderNo, orderNo, BigDecimal.ZERO, "OK", resp.body());
        }
        return TransferResult.fail(orderNo, BigDecimal.ZERO, "error_code=" + code, resp.body());
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        String sessionToken = loginForSessionToken(ctx, userId);
        if (!StringUtils.hasText(sessionToken)) {
            return "";
        }
        String playerId = resolvePlayerId(ctx, userId);
        Map<String, Object> param = new LinkedHashMap<>();
        param.put("agent_id", agentId(ctx));
        param.put("username", agentUsername(ctx));
        param.put("player_username", playerId);
        param.put("player_password", playerPassword(ctx, playerId));
        param.put("nickname", playerId);
        param.put("session_ip", "127.0.0.1");
        param.put("session_token", sessionToken);
        param.put("provider_id", 1);
        param.put("request_token", computeRequestToken(param, salt(ctx)));

        String url = ctx.requireApiGateway() + "/player/game_token.php";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), param, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || !"0".equals(textOrDefault(root, "error_code", ""))) {
            return "";
        }
        JsonNode games = root.path("provider_games");
        if (!games.isArray() || games.isEmpty()) {
            return "";
        }
        String gameUrl = textOrDefault(games.get(0), "game_url", "");
        String tableId = stripProviderPrefix(gameCode);
        if (!StringUtils.hasText(gameUrl) || !StringUtils.hasText(tableId)
                || "0".equals(tableId) || "LOBBY".equalsIgnoreCase(tableId)) {
            return gameUrl;
        }
        return gameUrl + "&openTable=" + encodeUrl(tableId);
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("100", "Ezugi Baccarat", "LIVE", ""),
                    buildCatalogItem("200", "Ezugi Roulette", "LIVE", ""),
                    buildCatalogItem("300", "Ezugi Teen Patti", "LIVE", "")
            );
        }
        Map<String, Object> param = new LinkedHashMap<>();
        param.put("DataSet", "game_types");
        param.put("APIID", apiId(ctx));
        param.put("APIUser", apiUser(ctx));
        param.put("RequestToken", computeRequestToken(param, access(ctx)));

        String url = StringUtils.hasText(ctx.recordUrl()) ? ctx.recordUrl() : ctx.requireApiGateway();
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), param, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        List<ThirdGameCatalogItem> items = new ArrayList<>();
        if (root == null) {
            return items;
        }
        JsonNode data = root.path("data");
        if (!data.isArray()) {
            return items;
        }
        for (JsonNode n : data) {
            String tableId = textOrDefault(n, "TableID", textOrDefault(n, "GameTypeID", ""));
            if (!StringUtils.hasText(tableId)) {
                continue;
            }
            String name = textOrDefault(n, "GameTypeName", textOrDefault(n, "TableName", tableId));
            items.add(buildCatalogItem(tableId, name, "LIVE", ""));
        }
        return items;
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        int offsetHours = ctx.extInt("offsetHours", 0);
        String startStr = start.plusHours(offsetHours).minusMinutes(2).format(ORDER_TIME_FMT);
        String endStr = end.plusHours(offsetHours).minusMinutes(2).format(ORDER_TIME_FMT);
        String url = StringUtils.hasText(ctx.recordUrl()) ? ctx.recordUrl() : ctx.requireApiGateway();
        String apiIdVal = apiId(ctx);
        String apiUserVal = apiUser(ctx);
        String accessKey = access(ctx);

        List<ThirdGameOrderItem> orders = new ArrayList<>();
        int page = 1;
        while (true) {
            Map<String, Object> param = new LinkedHashMap<>();
            param.put("DataSet", "per_round_report");
            param.put("APIID", apiIdVal);
            param.put("APIUser", apiUserVal);
            param.put("TimePeriod", 7);
            param.put("StartTime", startStr);
            param.put("EndTime", endStr);
            param.put("Limit", DEFAULT_PAGE_LIMIT);
            param.put("Page", page);
            param.put("RequestToken", computeRequestToken(param, accessKey));

            ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), param, parseProxy(ctx));
            JsonNode root = parseJson(resp.body());
            if (root == null || !root.hasNonNull("total_rows")) {
                break;
            }
            if (root.path("total_rows").asInt(0) <= 0) {
                break;
            }
            JsonNode data = root.path("data");
            if (data.isArray()) {
                for (JsonNode n : data) {
                    if (!"Game Credit".equalsIgnoreCase(textOrDefault(n, "BetType", ""))) {
                        continue;
                    }
                    Long userId = ctx.extractUserId(textOrDefault(n, "NickName", ""));
                    if (userId == null) {
                        continue;
                    }
                    String orderId = textOrDefault(n, "ID", "");
                    if (!StringUtils.hasText(orderId)) {
                        continue;
                    }
                    JsonNode gameJson = parseJson(textOrDefault(n, "GameString", ""));
                    BigDecimal bet = decimalOrZero(gameJson, "BetAmount").abs();
                    BigDecimal win = decimalOrZero(gameJson, "TotalWin").max(BigDecimal.ZERO);
                    String tableId = textOrDefault(n, "TableID", "UNKNOWN");
                    String roundId = textOrDefault(n, "RoundID", orderId);

                    orders.add(ThirdGameOrderItem.builder()
                            .roundOrderNo("EZUGI_" + orderId)
                            .externalRoundId(roundId)
                            .externalTxId(orderId)
                            .userId(userId)
                            .gameCode(normalizeGameCode(tableId))
                            .betAmount(bet)
                            .validBetAmount(bet)
                            .winAmount(win)
                            .outcome(win.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE")
                            .currency(ctx.currency())
                            .betTime(parseEpochOrIso(n.get("DateInserted"), end))
                            .settleTime(parseEpochOrIso(n.get("RoundDateTime"), end))
                            .rawPayload(n.toString())
                            .build());
                }
            }
            int pageNumber = root.path("page_number").asInt(0);
            if (pageNumber > 0 && pageNumber > page) {
                page++;
            } else {
                break;
            }
        }
        return orders;
    }
}
