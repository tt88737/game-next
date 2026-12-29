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
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SV388 斗鸡厂商 Transfer 适配器（对齐旧版 SV388Strategy.java：AWG/AEG Form 接口）。
 */
@Slf4j
@Component
public class Sv388TransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "SV388";
    private static final String DEFAULT_BET_LIMIT =
            "{\"SV388\":{\"LIVE\":{\"maxbet\":80000,\"minbet\":80,\"mindraw\":80,\"matchlimit\":400000,\"maxdraw\":10000}}}";
    private static final ZoneId UTC8_ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter SV_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    public Sv388TransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    private String cert(TransferContext ctx) {
        String custom = ctx.extStringFirst("cert", "apiCert");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.apiSecret(), "cert/apiSecret");
    }

    private String agentId(TransferContext ctx) {
        String custom = ctx.extStringFirst("agentId", "agent_id");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.merchantCode(), "agentId/merchantCode");
    }

    private String betLimit(TransferContext ctx) {
        String limit = ctx.extString("betLimit", "");
        return StringUtils.hasText(limit) ? limit : DEFAULT_BET_LIMIT;
    }

    @Override
    public boolean registerPlayer(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return true;
        }
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("cert", cert(ctx));
        form.put("agentId", agentId(ctx));
        form.put("userId", resolvePlayerId(ctx, userId));
        form.put("betLimit", betLimit(ctx));
        form.put("currency", ctx.currency());

        String url = ctx.requireApiGateway() + "/wallet/createMember";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return false;
        }
        String status = root.path("status").asText("");
        return "0000".equals(status) || "1001".equals(status);
    }

    @Override
    public BigDecimal getBalance(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return dryRunBalance(ctx);
        }
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("cert", cert(ctx));
        form.put("agentId", agentId(ctx));
        form.put("userIds", resolvePlayerId(ctx, userId));

        String url = ctx.requireApiGateway() + "/wallet/getBalance";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || !"0000".equals(root.path("status").asText(""))) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        JsonNode results = root.path("results");
        if (!results.isArray() || results.isEmpty()) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return decimalOrZero(results.get(0), "balance");
    }

    @Override
    public TransferResult deposit(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "IN");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, "/wallet/deposit");
    }

    @Override
    public TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "OUT");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, "/wallet/withdraw");
    }

    private TransferResult performTransfer(TransferContext ctx, Long userId, BigDecimal amount,
                                           String orderNo, String path) {
        BigDecimal scaled = amount.setScale(2, RoundingMode.DOWN);
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("cert", cert(ctx));
        form.put("agentId", agentId(ctx));
        form.put("userId", resolvePlayerId(ctx, userId));
        form.put("txCode", orderNo);
        form.put("transferAmount", scaled.toPlainString());

        String url = ctx.requireApiGateway() + path;
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", scaled, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", scaled, "响应无法解析", resp.body());
        }
        String status = root.path("status").asText("");
        if ("0000".equals(status)) {
            return TransferResult.ok(orderNo, orderNo, scaled, "OK", resp.body());
        }
        return TransferResult.pending(orderNo, orderNo, scaled, "status=" + status, resp.body());
    }

    @Override
    public TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, BigDecimal.ZERO, "CHECK");
        }
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("cert", cert(ctx));
        form.put("agentId", agentId(ctx));
        form.put("txCode", orderNo);

        String url = ctx.requireApiGateway() + "/wallet/checkTransferOperation";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, "查单响应为空", resp.body());
        }
        String status = root.path("status").asText("");
        String txStatus = root.path("txStatus").asText("");
        if ("0000".equals(status) && "1".equals(txStatus)) {
            return TransferResult.ok(orderNo, orderNo, BigDecimal.ZERO, "OK", resp.body());
        }
        // 移除旧版递归 + Thread.sleep(1000)，直接返回 PENDING 交由上游重试
        if ("0000".equals(status) && "2".equals(txStatus)) {
            return TransferResult.pending(orderNo, orderNo, BigDecimal.ZERO, "Pending", resp.body());
        }
        return TransferResult.fail(orderNo, BigDecimal.ZERO, "status=" + status + ",txStatus=" + txStatus, resp.body());
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        String extGame = stripProviderPrefix(gameCode);
        if (!StringUtils.hasText(extGame)) {
            extGame = "SV-LIVE-001";
        }
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("cert", cert(ctx));
        form.put("agentId", agentId(ctx));
        form.put("userId", resolvePlayerId(ctx, userId));
        form.put("platform", ctx.extString("platform", "SV388"));
        form.put("language", ctx.lang());
        form.put("gameType", ctx.extString("gameType", "LIVE"));
        form.put("gameCode", extGame);
        form.put("betLimit", betLimit(ctx));

        String url = ctx.requireApiGateway() + "/wallet/doLoginAndLaunchGame";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || !"0000".equals(root.path("status").asText(""))) {
            return "";
        }
        return root.path("url").asText("");
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("SV-LIVE-001", "SV388 Cockfight Live", "COCKFIGHT", "")
            );
        }
        // 旧版 SV388 无目录同步接口
        return List.of();
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        ZonedDateTime startUtc8 = start.atZone(ZoneOffset.UTC).withZoneSameInstant(UTC8_ZONE);
        String timeFrom = startUtc8.format(SV_TIME_FMT);
        String recordBase = StringUtils.hasText(ctx.recordUrl()) ? ctx.recordUrl() : ctx.requireApiGateway();

        Map<String, Object> form = new LinkedHashMap<>();
        form.put("cert", cert(ctx));
        form.put("agentId", agentId(ctx));
        form.put("timeFrom", timeFrom);
        form.put("status", 1);
        form.put("platform", ctx.extString("platform", "SV388"));

        ThirdHttpResponse resp = httpClient.postForm(recordBase + "/fetch/gzip/getTransactionByUpdateDate",
                Map.of(), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        List<ThirdGameOrderItem> orders = new ArrayList<>();
        if (root == null || !"0000".equals(root.path("status").asText(""))) {
            return orders;
        }
        JsonNode transactions = root.path("transactions");
        if (!transactions.isArray() || transactions.isEmpty()) {
            return orders;
        }
        for (JsonNode n : transactions) {
            String txStatus = textOrDefault(n, "txStatus", "");
            if (!"1".equals(txStatus) && !"-1".equals(txStatus)
                    && !"2".equals(txStatus) && !"3".equals(txStatus) && !"5".equals(txStatus)) {
                continue;
            }
            Long userId = ctx.extractUserId(textOrDefault(n, "userId", ""));
            if (userId == null) {
                continue;
            }
            String platformTxId = textOrDefault(n, "platformTxId", "");
            if (!StringUtils.hasText(platformTxId)) {
                continue;
            }
            BigDecimal bet = decimalOrZero(n, "betAmount").abs();
            BigDecimal win = decimalOrZero(n, "winAmount").max(BigDecimal.ZERO);
            String outcome = resolveOutcome(txStatus, win);
            BigDecimal validBet = ("CANCELLED".equals(outcome) || "VOID".equals(outcome))
                    ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP) : bet;
            orders.add(ThirdGameOrderItem.builder()
                    .roundOrderNo("SV388_" + platformTxId)
                    .externalRoundId(platformTxId)
                    .externalTxId(platformTxId)
                    .userId(userId)
                    .gameCode(normalizeGameCode(textOrDefault(n, "gameCode", "SV-LIVE-001")))
                    .betAmount(bet)
                    .validBetAmount(validBet)
                    .winAmount(win)
                    .outcome(outcome)
                    .currency(ctx.currency())
                    .betTime(parseEpochOrIso(n.get("betTime"), end))
                    .settleTime(parseEpochOrIso(n.get("txTime"), end))
                    .rawPayload(n.toString())
                    .build());
        }
        return orders;
    }

    private static String resolveOutcome(String txStatus, BigDecimal winAmount) {
        if ("-1".equals(txStatus)) {
            return "CANCELLED";
        }
        if ("2".equals(txStatus) || "3".equals(txStatus) || "5".equals(txStatus)) {
            return "VOID";
        }
        return winAmount.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE";
    }
}
