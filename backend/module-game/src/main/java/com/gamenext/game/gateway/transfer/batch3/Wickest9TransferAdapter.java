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
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 9Wickets（WICKEST9）体育/板球厂商 Transfer 适配器（对齐旧版 Wickest9Strategy.java：queryDomain 动态域名发现 + 零硬编码 cert）。
 */
@Slf4j
@Component
public class Wickest9TransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "WICKEST9";
    private static final String SUB_API_SERVER = "apiServer";
    private static final String SUB_EXCHANGE = "exchange";
    private static final List<Integer> REPORT_TYPES = List.of(0, 2, 3, 7);
    private static final int PAGE_SIZE = 2000;
    private static final DateTimeFormatter W9_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public Wickest9TransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    private String cert(TransferContext ctx) {
        String custom = ctx.extStringFirst("cert", "apiCert");
        // 彻底移除旧版 checkOrder 中硬编码 cert 的严重漏洞，全部从配置读取
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.apiSecret(), "cert/apiSecret");
    }

    private String website(TransferContext ctx) {
        String custom = ctx.extStringFirst("website", "site");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.appId(), "website/appId");
    }

    private String agentId(TransferContext ctx) {
        String custom = ctx.extStringFirst("agentId", "agent");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.merchantCode(), "agentId/merchantCode");
    }

    private int numericCurrency(TransferContext ctx) {
        int configured = ctx.extInt("currencyCode", -1);
        if (configured >= 0) {
            return configured;
        }
        try {
            return Integer.parseInt(ctx.currency());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private String normalizeGatewayUrl(String raw) {
        String trimmed = trimTrailingSlash(raw);
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        return "https://" + trimmed;
    }

    private String[] resolveDomain(TransferContext ctx, String subDomainKey) {
        String baseUrl = normalizeGatewayUrl(ctx.requireApiGateway());
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("cert", cert(ctx));
        String url = baseUrl + "/api/apiWallet/" + encodeUrl(website(ctx)) + "/queryDomain";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || root.path("status").asInt(-1) != 1) {
            return null;
        }
        JsonNode domains = root.path("domains");
        if (!domains.isArray() || domains.isEmpty()) {
            return null;
        }
        String domain = domains.get(0).path("domain").asText("");
        String sub = root.path("subDomains").path(subDomainKey).asText("");
        if (!StringUtils.hasText(domain) || !StringUtils.hasText(sub)) {
            return null;
        }
        return new String[]{domain, sub};
    }

    private String fetchUserKey(TransferContext ctx, String domain, String playerId) {
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("cert", cert(ctx));
        form.put("userId", playerId);
        form.put("userName", playerId);
        form.put("agent", agentId(ctx));
        form.put("currency", numericCurrency(ctx));
        String url = "https://apiinfo." + domain + "/api/apiWallet/" + encodeUrl(website(ctx)) + "/getKey";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || root.path("status").asInt(-1) != 1) {
            return "";
        }
        return root.path("key").asText("");
    }

    @Override
    public boolean registerPlayer(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return true;
        }
        String[] pair = resolveDomain(ctx, SUB_API_SERVER);
        if (pair == null) {
            return false;
        }
        String key = fetchUserKey(ctx, pair[0], resolvePlayerId(ctx, userId));
        return StringUtils.hasText(key);
    }

    @Override
    public BigDecimal getBalance(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return dryRunBalance(ctx);
        }
        String[] pair = resolveDomain(ctx, SUB_API_SERVER);
        if (pair == null) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("userIds", resolvePlayerId(ctx, userId));
        form.put("alluser", 0);
        form.put("cert", cert(ctx));
        String url = "https://" + pair[1] + "." + pair[0] + "/api/apiWallet/" + encodeUrl(website(ctx)) + "/getBalance";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || root.path("status").asInt(-1) != 1) {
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
        return performTransfer(ctx, userId, amount.abs(), orderNo, true);
    }

    @Override
    public TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "OUT");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, false);
    }

    private TransferResult performTransfer(TransferContext ctx, Long userId, BigDecimal amount,
                                           String orderNo, boolean isDeposit) {
        String[] pair = resolveDomain(ctx, SUB_API_SERVER);
        if (pair == null) {
            return TransferResult.fail(orderNo, amount, "queryDomain 域名发现失败", "");
        }
        BigDecimal scaled = amount.setScale(2, RoundingMode.DOWN);
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("userId", resolvePlayerId(ctx, userId));
        form.put("cert", cert(ctx));
        form.put("balance", scaled.toPlainString());
        form.put("tsCode", orderNo);
        if (!isDeposit) {
            form.put("withdrawtype", 0);
        }
        String action = isDeposit ? "deposit" : "withdraw";
        String url = "https://apiinfo." + pair[0] + "/api/apiWallet/" + encodeUrl(website(ctx)) + "/" + action;
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", scaled, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", scaled, "响应无法解析", resp.body());
        }
        int status = root.path("status").asInt(-1);
        if (status == 1 || status == 2) {
            return TransferResult.ok(orderNo, orderNo, scaled, "OK", resp.body());
        }
        if (status == 0) {
            return TransferResult.pending(orderNo, orderNo, scaled, "Pending", resp.body());
        }
        return TransferResult.fail(orderNo, scaled, "status=" + status, resp.body());
    }

    @Override
    public TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, BigDecimal.ZERO, "CHECK");
        }
        String[] pair = resolveDomain(ctx, SUB_API_SERVER);
        if (pair == null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, "queryDomain 域名发现失败", "");
        }
        String playerId = resolvePlayerId(ctx, userId);
        List<Map<String, String>> tsCodes = List.of(Map.of("userId", playerId, "tsCode", orderNo));
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("cert", cert(ctx));
        form.put("tsCodes", toJsonQuietly(tsCodes));
        String url = "https://apiinfo." + pair[0] + "/api/apiWallet/" + encodeUrl(website(ctx)) + "/checkTransferRecord";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, "查单响应为空", resp.body());
        }
        if (root.path("status").asInt(-1) != 1) {
            return TransferResult.fail(orderNo, BigDecimal.ZERO, "status=" + root.path("status").asInt(-1), resp.body());
        }
        JsonNode txNode = root.path("result").path(orderNo);
        int txStatus = txNode.path("status").asInt(-1);
        if (txStatus == 1012) {
            return TransferResult.ok(orderNo, orderNo, BigDecimal.ZERO, "OK", resp.body());
        }
        return TransferResult.fail(orderNo, BigDecimal.ZERO, "txStatus=" + txStatus, resp.body());
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        String[] pair = resolveDomain(ctx, SUB_EXCHANGE);
        if (pair == null) {
            return "";
        }
        String playerId = resolvePlayerId(ctx, userId);
        String key = fetchUserKey(ctx, pair[0], playerId);
        if (!StringUtils.hasText(key)) {
            return "";
        }
        return "https://" + pair[1] + "." + pair[0] + "/apiWallet/player/" + encodeUrl(website(ctx))
                + "/login?userId=" + encodeUrl(playerId)
                + "&key=" + encodeUrl(key);
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("W9_CRICKET", "9Wickets Cricket Exchange", "SPORTS", "")
            );
        }
        // 旧版 9Wickets 无目录同步接口
        return List.of();
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        String[] pair = resolveDomain(ctx, SUB_API_SERVER);
        if (pair == null) {
            return List.of();
        }
        String domain = pair[0];
        String site = website(ctx);
        String c = cert(ctx);
        long startMs = start.toInstant(ZoneOffset.UTC).toEpochMilli();
        boolean useDateRange = end != null && start.isBefore(end);
        String url = "https://apiinfo." + domain + "/api/apiWallet/" + encodeUrl(site)
                + (useDateRange ? "/queryBetHistoryForAllStatus" : "/queryBetHistoryForAllStatusByLastUpdateDate");

        List<ThirdGameOrderItem> orders = new ArrayList<>();
        for (Integer reportType : REPORT_TYPES) {
            int page = 1;
            while (true) {
                Map<String, Object> form = new LinkedHashMap<>();
                form.put("cert", c);
                if (useDateRange) {
                    form.put("startDate", start.format(W9_TIME_FMT));
                    form.put("endDate", end.format(W9_TIME_FMT));
                } else {
                    form.put("lastUpdateDate", startMs);
                }
                form.put("betStatus", -1);
                form.put("timeZone", 0);
                form.put("pageNumber", page);
                form.put("isTxnDetail", 0);
                form.put("reportType", reportType);

                ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
                JsonNode root = parseJson(resp.body());
                if (root == null || root.path("status").asInt(-1) != 1) {
                    break;
                }
                int count = 0;
                count += appendOrders(ctx, root.path("settled").path("resultList"), "SETTLED", orders, end);
                count += appendOrders(ctx, root.path("cancelled").path("resultList"), "CANCELLED", orders, end);
                count += appendOrders(ctx, root.path("voided").path("resultList"), "VOID", orders, end);
                if (count < PAGE_SIZE) {
                    break;
                }
                page++;
            }
        }
        return orders;
    }

    private int appendOrders(TransferContext ctx, JsonNode list, String statusType,
                             List<ThirdGameOrderItem> target, LocalDateTime fallbackTime) {
        if (list == null || !list.isArray() || list.isEmpty()) {
            return 0;
        }
        int added = 0;
        for (JsonNode n : list) {
            Long userId = ctx.extractUserId(textOrDefault(n, "userId", ""));
            if (userId == null) {
                continue;
            }
            String betId = textOrDefault(n, "betId", "");
            if (!StringUtils.hasText(betId)) {
                continue;
            }
            BigDecimal stake = n.hasNonNull("matchStake")
                    ? decimalOrZero(n, "matchStake").abs()
                    : decimalOrZero(n, "matchAmount").abs();
            BigDecimal profitLoss = decimalOrZero(n, "profitLoss");
            BigDecimal award = "SETTLED".equals(statusType)
                    ? profitLoss.add(stake).max(BigDecimal.ZERO)
                    : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
            String outcome = "SETTLED".equals(statusType)
                    ? (award.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE")
                    : statusType;
            BigDecimal validBet = "SETTLED".equals(statusType) ? stake : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
            String roundOrderNo = "SETTLED".equals(statusType)
                    ? "W9_" + betId
                    : "W9_" + textOrDefault(n, "categoryType", "0") + "_" + betId;
            target.add(ThirdGameOrderItem.builder()
                    .roundOrderNo(roundOrderNo)
                    .externalRoundId(betId)
                    .externalTxId(betId)
                    .userId(userId)
                    .gameCode(normalizeGameCode("W9_CRICKET"))
                    .betAmount(stake)
                    .validBetAmount(validBet)
                    .winAmount(award)
                    .outcome(outcome)
                    .currency(ctx.currency())
                    .betTime(parseEpochOrIso(n.get("betPlaced"), fallbackTime))
                    .settleTime(parseEpochOrIso(n.get("matchSettledDate"), fallbackTime))
                    .rawPayload(n.toString())
                    .build());
            added++;
        }
        return added;
    }
}
