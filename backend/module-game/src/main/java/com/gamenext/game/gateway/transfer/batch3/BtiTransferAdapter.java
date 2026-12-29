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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * BTI 体育厂商 Transfer 适配器（对齐旧版 BTIStrategy.java：XML 钱包接口 + /authorize_v2 & /get-history-bets-paging JSON 拉单）。
 */
@Slf4j
@Component
public class BtiTransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "BTI";
    private static final DateTimeFormatter BTI_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final int PAGE_SIZE = 1000;

    public BtiTransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    private String agentUserName(TransferContext ctx) {
        String custom = ctx.extStringFirst("agentUserName", "AgentUserName");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.merchantCode(), "agentUserName/merchantCode");
    }

    private String agentPassword(TransferContext ctx) {
        String custom = ctx.extStringFirst("agentPassword", "AgentPassword");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.apiSecret(), "agentPassword/apiSecret");
    }

    @Override
    public boolean registerPlayer(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return true;
        }
        String playerId = resolvePlayerId(ctx, userId);
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("AgentUserName", agentUserName(ctx));
        form.put("AgentPassword", agentPassword(ctx));
        form.put("MerchantCustomerCode", playerId);
        form.put("LoginName", playerId);
        form.put("CurrencyCode", ctx.currency());
        form.put("CountryCode", ctx.extString("countryCode", ctx.lang()));
        form.put("City", ctx.extString("city", "City"));
        form.put("FirstName", ctx.extString("firstName", "Player"));
        form.put("LastName", ctx.extString("lastName", String.valueOf(userId)));
        form.put("Group1ID", ctx.extInt("group1Id", 0));

        String url = ctx.requireApiGateway() + "/CreateUserNew";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        String errorCode = parseXmlTag(resp.body(), "ErrorCode");
        return "NoError".equals(errorCode) || "DuplicateMerchantCustomerCode".equals(errorCode);
    }

    @Override
    public BigDecimal getBalance(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return dryRunBalance(ctx);
        }
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("AgentUserName", agentUserName(ctx));
        form.put("AgentPassword", agentPassword(ctx));
        form.put("MerchantCustomerCode", resolvePlayerId(ctx, userId));

        String url = ctx.requireApiGateway() + "/GetBalance";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        String errorCode = parseXmlTag(resp.body(), "ErrorCode");
        if (!"NoError".equals(errorCode)) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        String bal = parseXmlTag(resp.body(), "Balance");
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
        return performTransfer(ctx, userId, amount.abs(), orderNo, "/TransferToWHL", true);
    }

    @Override
    public TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "OUT");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, "/TransferFromWHL", false);
    }

    private TransferResult performTransfer(TransferContext ctx, Long userId, BigDecimal amount,
                                           String orderNo, String path, boolean isDeposit) {
        BigDecimal scaled = amount.setScale(2, RoundingMode.DOWN);
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("agentUserName", agentUserName(ctx));
        form.put("agentPassword", agentPassword(ctx));
        form.put("MerchantCustomerCode", resolvePlayerId(ctx, userId));
        form.put("Amount", scaled.toPlainString());
        form.put("RefTransactionCode", orderNo);
        if (isDeposit) {
            form.put("BonusCode", "");
        }

        String url = ctx.requireApiGateway() + path;
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", scaled, resp.error(), resp.body());
        }
        String errorCode = parseXmlTag(resp.body(), "ErrorCode");
        if (!StringUtils.hasText(errorCode)) {
            return TransferResult.pending(orderNo, "", scaled, "XML 响应缺少 ErrorCode", resp.body());
        }
        if ("NoError".equals(errorCode)) {
            String extTxId = parseXmlTag(resp.body(), "TransactionID");
            return TransferResult.ok(orderNo, StringUtils.hasText(extTxId) ? extTxId : orderNo, scaled, "NoError", resp.body());
        }
        return TransferResult.fail(orderNo, scaled, errorCode, resp.body());
    }

    @Override
    public TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, BigDecimal.ZERO, "CHECK");
        }
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("AgentUserName", agentUserName(ctx));
        form.put("AgentPassword", agentPassword(ctx));
        form.put("RefTransactionCode", orderNo);

        String url = ctx.requireApiGateway() + "/CheckTransaction";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, resp.error(), resp.body());
        }
        String errorCode = parseXmlTag(resp.body(), "ErrorCode");
        if (!StringUtils.hasText(errorCode)) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, "查单 XML 响应为空", resp.body());
        }
        // 修复旧版将 "MerchantCustomerCode" 误判成功的缺陷，仅 NoError 视为成功
        if ("NoError".equals(errorCode)) {
            String extTxId = parseXmlTag(resp.body(), "TransactionID");
            return TransferResult.ok(orderNo, StringUtils.hasText(extTxId) ? extTxId : orderNo, BigDecimal.ZERO, "NoError", resp.body());
        }
        return TransferResult.fail(orderNo, BigDecimal.ZERO, errorCode, resp.body());
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        String playerId = resolvePlayerId(ctx, userId);
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("agentUserName", agentUserName(ctx));
        form.put("agentPassword", agentPassword(ctx));
        form.put("MerchantCustomerCode", playerId);

        String url = ctx.requireApiGateway() + "/GetCustomerAuthToken";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        String errorCode = parseXmlTag(resp.body(), "ErrorCode");
        if (!"NoError".equals(errorCode)) {
            return "";
        }
        String authToken = parseXmlTag(resp.body(), "AuthToken");
        if (!StringUtils.hasText(authToken)) {
            return "";
        }
        String loginBase = StringUtils.hasText(ctx.gameUrl()) ? ctx.gameUrl() : ctx.requireApiGateway();
        return loginBase + "?operatorToken=" + encodeUrl(authToken);
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("SPORTS", "BTi Sportsbook", "SPORTS", "")
            );
        }
        // 旧版 BTI 未提供游戏目录同步接口
        return List.of();
    }

    private String fetchDataToken(TransferContext ctx) {
        String recordBase = StringUtils.hasText(ctx.recordUrl()) ? ctx.recordUrl() : ctx.requireApiGateway();
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("agentUserName", agentUserName(ctx));
        form.put("agentPassword", agentPassword(ctx));
        ThirdHttpResponse resp = httpClient.postForm(recordBase + "/authorize_v2", Map.of(), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || root.path("errorCode").asInt(-1) != 0) {
            return "";
        }
        return root.path("token").asText("");
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        String token = fetchDataToken(ctx);
        if (!StringUtils.hasText(token)) {
            return List.of();
        }
        String recordBase = StringUtils.hasText(ctx.recordUrl()) ? ctx.recordUrl() : ctx.requireApiGateway();
        int offsetHours = ctx.extInt("offsetHours", 0);
        String fromStr = start.plusHours(offsetHours).minusMinutes(10).format(BTI_TIME_FMT);
        String toStr = end.plusHours(offsetHours).minusMinutes(10).format(BTI_TIME_FMT);
        String url = recordBase + "/get-history-bets-paging?token=" + encodeUrl(token);

        List<ThirdGameOrderItem> orders = new ArrayList<>();
        int page = 0;
        while (true) {
            Map<String, Object> form = new LinkedHashMap<>();
            form.put("From", fromStr);
            form.put("To", toStr);
            form.put("size", 5000);
            form.put("Rowperpage", PAGE_SIZE);
            form.put("Page", page);

            ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
            JsonNode root = parseJson(resp.body());
            if (root == null || root.path("errorCode").asInt(-1) != 0) {
                break;
            }
            JsonNode bets = root.path("Bets");
            if (!bets.isArray() || bets.isEmpty()) {
                break;
            }
            for (JsonNode n : bets) {
                String status = textOrDefault(n, "BetStatus", "");
                if ("Opened".equalsIgnoreCase(status)) {
                    continue;
                }
                Long userId = ctx.extractUserId(textOrDefault(n, "MerchantCustomerID", ""));
                if (userId == null) {
                    continue;
                }
                String purchaseId = textOrDefault(n, "PurchaseID", "");
                if (!StringUtils.hasText(purchaseId)) {
                    continue;
                }
                BigDecimal stake = decimalOrZero(n, "TotalStake").abs();
                BigDecimal ret = decimalOrZero(n, "Return").max(BigDecimal.ZERO);
                String outcome = resolveOutcome(status, ret);
                BigDecimal validBet = "SETTLED".equals(outcome) || "WIN".equals(outcome) || "LOSE".equals(outcome)
                        ? stake : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
                orders.add(ThirdGameOrderItem.builder()
                        .roundOrderNo("BTI_" + purchaseId)
                        .externalRoundId(purchaseId)
                        .externalTxId(purchaseId)
                        .userId(userId)
                        .gameCode(normalizeGameCode("SPORTS"))
                        .betAmount(stake)
                        .validBetAmount(validBet)
                        .winAmount(ret)
                        .outcome(outcome)
                        .currency(ctx.currency())
                        .betTime(parseEpochOrIso(n.get("CreationDate"), end))
                        .settleTime(parseEpochOrIso(n.get("UpdateDate"), end))
                        .rawPayload(n.toString())
                        .build());
            }
            if (bets.size() < PAGE_SIZE) {
                break;
            }
            page++;
        }
        return orders;
    }

    private static String resolveOutcome(String status, BigDecimal returnAmount) {
        if ("Canceled".equalsIgnoreCase(status)) {
            return "CANCELLED";
        }
        if ("Declined".equalsIgnoreCase(status)) {
            return "VOID";
        }
        return returnAmount.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE";
    }
}
