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
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AE Sexy (AWC/AWG) 真人视讯 Transfer 适配器（对齐旧版 SexyVideoStrategy.java）。
 * 零硬编码密钥，全部凭据从 TransferContext / extConfig 读取。
 */
@Slf4j
@Component
public class SexyVideoTransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "SEXY_VIDEO";
    private static final String DEFAULT_BET_LIMIT = "{\"SEXYBCRT\":{\"LIVE\":{\"limitId\":[171501]}}}";
    private static final ZoneId UTC8_ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter AWC_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    public SexyVideoTransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    /**
     * 将 UTC LocalDateTime 格式化为 AWC 拉单接口要求的 UTC+8 ISO-8601 字符串。
     */
    public static String formatAwcTimeFrom(LocalDateTime utcTime) {
        return utcTime.atZone(ZoneOffset.UTC).withZoneSameInstant(UTC8_ZONE).format(AWC_TIME_FMT);
    }

    private String cert(TransferContext ctx) {
        String custom = ctx.extString("cert");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.apiSecret(), "cert");
    }

    private String agentId(TransferContext ctx) {
        String custom = ctx.extStringFirst("agentId", "agent_id");
        String fallback = StringUtils.hasText(ctx.merchantCode()) ? ctx.merchantCode() : ctx.appId();
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : fallback, "agentId");
    }

    private String platform(TransferContext ctx) {
        return ctx.extString("platform", "SEXYBCRT");
    }

    private String hall(TransferContext ctx) {
        return ctx.extString("hall", "SEXY");
    }

    private String betLimit(TransferContext ctx) {
        return ctx.extString("betLimit", DEFAULT_BET_LIMIT);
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
        String status = textOrDefault(root, "status", "");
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
        if (root == null || !"0000".equals(textOrDefault(root, "status", ""))) {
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
        return executeTransfer(ctx, userId, amount.abs(), orderNo, "/wallet/deposit");
    }

    @Override
    public TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "OUT");
        }
        return executeTransfer(ctx, userId, amount.abs(), orderNo, "/wallet/withdraw");
    }

    private TransferResult executeTransfer(TransferContext ctx, Long userId, BigDecimal amount, String orderNo, String path) {
        BigDecimal scaled = amount.setScale(4, RoundingMode.HALF_UP);
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("cert", cert(ctx));
        form.put("agentId", agentId(ctx));
        form.put("userId", resolvePlayerId(ctx, userId));
        form.put("txCode", orderNo);
        form.put("transferAmount", scaled.toPlainString());

        String url = ctx.requireApiGateway() + path;
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, orderNo, scaled, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, orderNo, scaled, "AE Sexy 转账响应解析失败", resp.body());
        }
        String status = textOrDefault(root, "status", "");
        if ("0000".equals(status)) {
            return TransferResult.ok(orderNo, orderNo, scaled, "OK", resp.body());
        }
        // 非 0000 状态沿用旧版谨慎策略，置为 PENDING 待查单确认
        return TransferResult.pending(orderNo, orderNo, scaled, textOrDefault(root, "desc", "status=" + status), resp.body());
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
            return TransferResult.pending(orderNo, orderNo, BigDecimal.ZERO, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, orderNo, BigDecimal.ZERO, "AE Sexy 查单响应解析失败", resp.body());
        }
        String status = textOrDefault(root, "status", "");
        String txStatus = textOrDefault(root, "txStatus", "");
        if ("0000".equals(status) && "1".equals(txStatus)) {
            return TransferResult.ok(orderNo, orderNo, BigDecimal.ZERO, "OK", resp.body());
        }
        if ("0000".equals(status) && "2".equals(txStatus)) {
            return TransferResult.pending(orderNo, orderNo, BigDecimal.ZERO, "txStatus=2(处理中)", resp.body());
        }
        return TransferResult.fail(orderNo, BigDecimal.ZERO, "status=" + status + ",txStatus=" + txStatus, resp.body());
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("cert", cert(ctx));
        form.put("agentId", agentId(ctx));
        form.put("userId", resolvePlayerId(ctx, userId));
        form.put("platform", platform(ctx));
        form.put("isLaunchGameTable", false);
        form.put("language", ctx.lang());
        form.put("hall", hall(ctx));
        form.put("gameCode", stripProviderPrefix(gameCode));
        form.put("gameType", "LIVE");

        String url = ctx.requireApiGateway() + "/wallet/doLoginAndLaunchGame";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || !"0000".equals(textOrDefault(root, "status", ""))) {
            return "";
        }
        return textOrDefault(root, "url", "");
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("MX-LIVE-001", "Sexy Baccarat Classic", "LIVE", ""),
                    buildCatalogItem("MX-LIVE-006", "Sexy Dragon Tiger", "LIVE", ""),
                    buildCatalogItem("MX-LIVE-012", "Sexy Roulette", "LIVE", "")
            );
        }
        // 旧版 AE Sexy 未提供目录拉取接口，需在后台维护
        return new ArrayList<>();
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("cert", cert(ctx));
        form.put("agentId", agentId(ctx));
        form.put("timeFrom", formatAwcTimeFrom(start));
        form.put("status", 1);
        form.put("platform", platform(ctx));

        String baseUrl = StringUtils.hasText(ctx.recordUrl()) ? ctx.recordUrl() : ctx.requireApiGateway();
        String url = baseUrl + "/fetch/gzip/getTransactionByUpdateDate";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        List<ThirdGameOrderItem> orders = new ArrayList<>();
        if (root == null || !"0000".equals(textOrDefault(root, "status", ""))) {
            return orders;
        }
        JsonNode txList = root.path("transactions");
        if (!txList.isArray()) {
            return orders;
        }
        for (JsonNode n : txList) {
            if (!"1".equals(textOrDefault(n, "txStatus", ""))) {
                continue;
            }
            Long userId = ctx.extractUserId(textOrDefault(n, "userId", ""));
            if (userId == null) {
                continue;
            }
            String txId = textOrDefault(n, "platformTxId", "");
            if (!StringUtils.hasText(txId)) {
                continue;
            }
            String gameCode = textOrDefault(n, "gameCode", "UNKNOWN");
            String roundId = textOrDefault(n, "roundId", txId);
            BigDecimal bet = decimalOrZero(n, "betAmount").abs();
            BigDecimal win = decimalOrZero(n, "winAmount").max(BigDecimal.ZERO);

            orders.add(ThirdGameOrderItem.builder()
                    .roundOrderNo("SEXY_" + txId)
                    .externalRoundId(roundId)
                    .externalTxId(txId)
                    .userId(userId)
                    .gameCode(normalizeGameCode(gameCode))
                    .betAmount(bet)
                    .validBetAmount(bet)
                    .winAmount(win)
                    .outcome(win.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE")
                    .currency(ctx.currency())
                    .betTime(parseEpochOrIso(n.get("betTime"), end))
                    .settleTime(parseEpochOrIso(n.get("txTime"), end))
                    .rawPayload(n.toString())
                    .build());
        }
        return orders;
    }
}
