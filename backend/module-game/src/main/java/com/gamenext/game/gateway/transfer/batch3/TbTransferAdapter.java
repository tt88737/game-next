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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * TB 电子与棋牌合并 Transfer 适配器（合并旧版 TBStrategy.java + TBChessStrategy.java，彻底去除硬编码测试密钥与 URL）。
 */
@Slf4j
@Component
public class TbTransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "TB";

    public TbTransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    private String pid(TransferContext ctx) {
        String custom = ctx.extStringFirst("pid", "PID");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.merchantCode(), "pid/merchantCode");
    }

    private String apiKey(TransferContext ctx) {
        String custom = ctx.extStringFirst("key", "apiKey", "apikey");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.apiSecret(), "key/apiSecret");
    }

    private Map<String, Object> baseParams(TransferContext ctx, String method) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("pid", pid(ctx));
        params.put("ver", ctx.extString("ver", "2.0.0"));
        params.put("method", method);
        return params;
    }

    /**
     * TB 签名算法：TreeMap 字典序拼接 key=value&... + "&apikey=" + apiKey -> MD5 大写十六进制。
     */
    public static String computeSign(Map<String, ?> params, String apiKey) {
        Map<String, Object> sorted = new TreeMap<>();
        if (params != null) {
            for (Map.Entry<String, ?> entry : params.entrySet()) {
                if (StringUtils.hasText(entry.getKey()) && !"sign".equalsIgnoreCase(entry.getKey()) && entry.getValue() != null) {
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
        sb.append("&apikey=").append(apiKey == null ? "" : apiKey);
        return md5Hex(sb.toString()).toUpperCase(Locale.ROOT);
    }

    private String methodUrl(TransferContext ctx, String method) {
        return trimTrailingSlash(ctx.requireApiGateway()) + "/" + method;
    }

    @Override
    public boolean registerPlayer(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return true;
        }
        Map<String, Object> params = baseParams(ctx, "REGISTER");
        params.put("username", resolvePlayerId(ctx, userId));
        params.put("org", ctx.extInt("org", 1));
        params.put("ip", ctx.extString("clientIp", "127.0.0.1"));
        params.put("sign", computeSign(params, apiKey(ctx)));

        ThirdHttpResponse resp = httpClient.postJson(methodUrl(ctx, "REGISTER"), Map.of(), params, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return false;
        }
        int code = root.path("code").asInt(-1);
        return code == 0;
    }

    @Override
    public BigDecimal getBalance(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return dryRunBalance(ctx);
        }
        // 修复旧版 TBStrategy.getBalance 误用 TEST_URL 与 merchantCode 当 memberPrefix 的严重 bug
        Map<String, Object> params = baseParams(ctx, "BALANCE");
        params.put("username", resolvePlayerId(ctx, userId));
        params.put("sign", computeSign(params, apiKey(ctx)));

        ThirdHttpResponse resp = httpClient.postJson(methodUrl(ctx, "BALANCE"), Map.of(), params, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || root.path("code").asInt(-1) != 0) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return decimalOrZero(root, "balance");
    }

    @Override
    public TransferResult deposit(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "IN");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, "DEPOSIT");
    }

    @Override
    public TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "OUT");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, "WITHDRAW");
    }

    private TransferResult performTransfer(TransferContext ctx, Long userId, BigDecimal amount,
                                           String orderNo, String method) {
        BigDecimal scaled = amount.setScale(2, RoundingMode.DOWN);
        Map<String, Object> params = baseParams(ctx, method);
        params.put("username", resolvePlayerId(ctx, userId));
        params.put("orderid", orderNo);
        params.put("amount", scaled.toPlainString());
        params.put("sign", computeSign(params, apiKey(ctx)));

        ThirdHttpResponse resp = httpClient.postJson(methodUrl(ctx, method), Map.of(), params, parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", scaled, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", scaled, "响应无法解析", resp.body());
        }
        int code = root.path("code").asInt(-1);
        if (code == 0) {
            String extTxId = root.path("orderid").asText(orderNo);
            return TransferResult.ok(orderNo, extTxId, scaled, "OK", resp.body());
        }
        return TransferResult.fail(orderNo, scaled, root.path("message").asText("code=" + code), resp.body());
    }

    @Override
    public TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, BigDecimal.ZERO, "CHECK");
        }
        // 补齐旧版 checkTransferStatus 恒返回 false 的缺陷
        Map<String, Object> params = baseParams(ctx, "CHECK");
        params.put("orderid", orderNo);
        params.put("sign", computeSign(params, apiKey(ctx)));

        ThirdHttpResponse resp = httpClient.postJson(methodUrl(ctx, "CHECK"), Map.of(), params, parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, "查单响应为空", resp.body());
        }
        int code = root.path("code").asInt(-1);
        if (code == 0) {
            int status = root.path("status").asInt(-1);
            if (status == 1) {
                return TransferResult.ok(orderNo, orderNo, BigDecimal.ZERO, "OK", resp.body());
            }
            if (status == 0) {
                return TransferResult.pending(orderNo, orderNo, BigDecimal.ZERO, "Pending", resp.body());
            }
        }
        return TransferResult.fail(orderNo, BigDecimal.ZERO, root.path("message").asText("code=" + code), resp.body());
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        String extGame = stripProviderPrefix(gameCode);
        Map<String, Object> params = baseParams(ctx, "LOGIN");
        params.put("username", resolvePlayerId(ctx, userId));
        try {
            params.put("app_id", Integer.valueOf(extGame));
        } catch (NumberFormatException ignored) {
            params.put("app_id", extGame);
        }
        params.put("ip", ctx.extString("clientIp", "127.0.0.1"));
        params.put("lang", ctx.lang());
        params.put("sign", computeSign(params, apiKey(ctx)));

        ThirdHttpResponse resp = httpClient.postJson(methodUrl(ctx, "LOGIN"), Map.of(), params, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || root.path("code").asInt(-1) != 0) {
            return "";
        }
        return root.path("url").asText("");
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("1001", "TB Slot Classic", "SLOT", ""),
                    buildCatalogItem("2001", "TB Chess Poker", "CHESS", "")
            );
        }
        // 旧版 TB/TBChess 无目录同步接口
        return List.of();
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        // 合并自 TBChessStrategy 的 GAMELOG 增量拉单协议，移除旧版 RedisUtil 硬依赖改由 cursor 传入
        int index = parseCursorInt(cursor);
        Map<String, Object> params = baseParams(ctx, "GAMELOG");
        params.put("index", index);
        params.put("count", ctx.extInt("pageSize", 5000));
        params.put("org", ctx.extInt("org", 1));
        params.put("sign", computeSign(params, apiKey(ctx)));

        ThirdHttpResponse resp = httpClient.postJson(methodUrl(ctx, "GAMELOG"), Map.of(), params, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        List<ThirdGameOrderItem> orders = new ArrayList<>();
        if (root == null || root.path("code").asInt(-1) != 0) {
            return orders;
        }
        JsonNode list = root.path("list");
        if (!list.isArray() || list.isEmpty()) {
            return orders;
        }
        for (JsonNode n : list) {
            Long userId = ctx.extractUserId(textOrDefault(n, "user_name", ""));
            if (userId == null) {
                continue;
            }
            String recordId = textOrDefault(n, "game_record", "");
            if (!StringUtils.hasText(recordId)) {
                continue;
            }
            BigDecimal bet = decimalOrZero(n, "total_pay").abs();
            BigDecimal profit = decimalOrZero(n, "profit");
            BigDecimal award = profit.add(bet).max(BigDecimal.ZERO);
            String appId = textOrDefault(n, "app_id", "UNKNOWN");
            orders.add(ThirdGameOrderItem.builder()
                    .roundOrderNo("TB_" + recordId)
                    .externalRoundId(recordId)
                    .externalTxId(recordId)
                    .userId(userId)
                    .gameCode(normalizeGameCode(appId))
                    .betAmount(bet)
                    .validBetAmount(bet)
                    .winAmount(award)
                    .outcome(award.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE")
                    .currency(ctx.currency())
                    .betTime(parseEpochOrIso(n.get("start_time"), end))
                    .settleTime(parseEpochOrIso(n.get("end_time"), end))
                    .rawPayload(n.toString())
                    .build());
        }
        return orders;
    }

    private static int parseCursorInt(String cursor) {
        if (!StringUtils.hasText(cursor)) {
            return 0;
        }
        try {
            return Integer.parseInt(cursor.trim());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }
}
