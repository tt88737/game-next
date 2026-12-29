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
 * SPRIBE 厂商 Transfer 适配器（对齐旧版 SPRIBEStrategy.java：/Player/Register、/Player/GetBalance、/Transaction/PerformTransfer）。
 */
@Slf4j
@Component
public class SpribeTransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "SPRIBE";
    private static final DateTimeFormatter SPRIBE_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm.ss");

    public SpribeTransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    private String merchantCode(TransferContext ctx) {
        String custom = ctx.extStringFirst("merchantCode", "MerchantCode");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.merchantCode(), "merchantCode");
    }

    private String productWallet(TransferContext ctx) {
        String wallet = ctx.extStringFirst("productWallet", "ProductWallet");
        return StringUtils.hasText(wallet) ? wallet : "spribe";
    }

    @Override
    public boolean registerPlayer(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return true;
        }
        String playerId = resolvePlayerId(ctx, userId);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("MerchantCode", merchantCode(ctx));
        body.put("PlayerId", playerId);
        body.put("Currency", ctx.currency());
        body.put("Password", sha256Hex(playerId).substring(0, 16));

        String url = ctx.requireApiGateway() + "/Player/Register";
        ThirdHttpResponse resp = httpClient.postJson(url, Map.of(), body, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return false;
        }
        int code = root.path("Code").asInt(-1);
        return code == 0 || code == 503;
    }

    @Override
    public BigDecimal getBalance(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return dryRunBalance(ctx);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("MerchantCode", merchantCode(ctx));
        body.put("PlayerId", resolvePlayerId(ctx, userId));
        body.put("ProductWallet", productWallet(ctx));

        String url = ctx.requireApiGateway() + "/Player/GetBalance";
        ThirdHttpResponse resp = httpClient.postJson(url, Map.of(), body, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || root.path("Code").asInt(-1) != 0) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return decimalOrZero(root, "Balance");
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
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("MerchantCode", merchantCode(ctx));
        body.put("PlayerId", resolvePlayerId(ctx, userId));
        body.put("ProductWallet", productWallet(ctx));
        body.put("TransactionId", orderNo);
        body.put("Amount", signedAmount.setScale(2, RoundingMode.DOWN).toPlainString());
        body.put("RequestTime", LocalDateTime.now(ZoneOffset.UTC).format(SPRIBE_TIME_FMT));

        String url = ctx.requireApiGateway() + "/Transaction/PerformTransfer";
        ThirdHttpResponse resp = httpClient.postJson(url, Map.of(), body, parseProxy(ctx));
        BigDecimal absAmount = signedAmount.abs();
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", absAmount, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", absAmount, "响应无法解析", resp.body());
        }
        int code = root.path("Code").asInt(-1);
        String status = root.path("Status").asText("");
        if (code == 0 && "Approved".equalsIgnoreCase(status)) {
            return TransferResult.ok(orderNo, orderNo, absAmount, "Approved", resp.body());
        }
        if ("Processed".equalsIgnoreCase(status)) {
            return TransferResult.pending(orderNo, orderNo, absAmount, "Processed", resp.body());
        }
        return TransferResult.fail(orderNo, absAmount, root.path("Message").asText("Code=" + code), resp.body());
    }

    @Override
    public TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, BigDecimal.ZERO, "CHECK");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("MerchantCode", merchantCode(ctx));
        body.put("PlayerId", resolvePlayerId(ctx, userId));
        body.put("ProductWallet", productWallet(ctx));
        body.put("TransactionId", orderNo);

        String url = ctx.requireApiGateway() + "/Transaction/CheckTransferStatus";
        ThirdHttpResponse resp = httpClient.postJson(url, Map.of(), body, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, "查单响应为空", resp.body());
        }
        int code = root.path("Code").asInt(-1);
        if (code == 0) {
            return TransferResult.ok(orderNo, orderNo, BigDecimal.ZERO, root.path("Message").asText("OK"), resp.body());
        }
        return TransferResult.fail(orderNo, BigDecimal.ZERO, root.path("Message").asText("Code=" + code), resp.body());
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("MerchantCode", merchantCode(ctx));
        body.put("PlayerId", resolvePlayerId(ctx, userId));
        body.put("GameCode", stripProviderPrefix(gameCode));
        body.put("Language", ctx.lang());
        body.put("IpAddress", "0.0.0.0");
        body.put("ProductWallet", productWallet(ctx));

        String url = ctx.requireApiGateway() + "/Game/NewLaunchGame";
        ThirdHttpResponse resp = httpClient.postJson(url, Map.of(), body, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || root.path("Code").asInt(-1) != 0) {
            return "";
        }
        return root.path("GameUrl").asText("");
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("AVIATOR", "Aviator", "CRASH", ""),
                    buildCatalogItem("MINES", "Mines", "MINES", ""),
                    buildCatalogItem("PLINKO", "Plinko", "CRASH", "")
            );
        }
        // 旧版 SPRIBE 未提供游戏目录同步接口，由后台手动维护
        return List.of();
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        String baseUrl = StringUtils.hasText(ctx.recordUrl()) ? ctx.recordUrl() : ctx.requireApiGateway();
        String url = baseUrl + "/Report/GetBetLog";
        int offsetHours = ctx.extInt("offsetHours", 0);
        String startStr = start.plusHours(offsetHours).minusMinutes(3).format(SPRIBE_TIME_FMT);
        String endStr = end.plusHours(offsetHours).minusMinutes(3).format(SPRIBE_TIME_FMT);

        List<ThirdGameOrderItem> orders = new ArrayList<>();
        int page = 1;
        while (true) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("MerchantCode", merchantCode(ctx));
            body.put("StartDate", startStr);
            body.put("EndDate", endStr);
            body.put("Page", page);
            body.put("PageSize", 50000);
            body.put("ProductWallet", productWallet(ctx));
            body.put("Currency", ctx.currency());

            ThirdHttpResponse resp = httpClient.postJson(url, Map.of(), body, parseProxy(ctx));
            JsonNode root = parseJson(resp.body());
            if (root == null) {
                break;
            }
            int code = root.path("Code").asInt(-1);
            if (code == 558 || code != 0) {
                break;
            }
            JsonNode result = root.path("Result");
            if (!result.isArray() || result.isEmpty()) {
                break;
            }
            for (JsonNode n : result) {
                if (!"Settled".equalsIgnoreCase(textOrDefault(n, "Status", ""))) {
                    continue;
                }
                Long userId = ctx.extractUserId(textOrDefault(n, "PlayerId", ""));
                if (userId == null) {
                    continue;
                }
                String roundId = textOrDefault(n, "RoundId", "");
                if (!StringUtils.hasText(roundId)) {
                    continue;
                }
                BigDecimal bet = decimalOrZero(n, "BetAmount").abs();
                BigDecimal winLoss = decimalOrZero(n, "WinLoss");
                BigDecimal award = winLoss.add(bet).max(BigDecimal.ZERO);
                String gameId = textOrDefault(n, "GameId", "UNKNOWN");
                orders.add(ThirdGameOrderItem.builder()
                        .roundOrderNo("SPRIBE_" + roundId)
                        .externalRoundId(roundId)
                        .externalTxId(roundId)
                        .userId(userId)
                        .gameCode(normalizeGameCode(gameId))
                        .betAmount(bet)
                        .validBetAmount(bet)
                        .winAmount(award)
                        .outcome(award.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE")
                        .currency(ctx.currency())
                        .betTime(parseEpochOrIso(n.get("BetDate"), end))
                        .settleTime(parseEpochOrIso(n.get("SettlementDate"), end))
                        .rawPayload(n.toString())
                        .build());
            }
            int totalPage = root.path("Pagination").path("TotalPage").asInt(1);
            if (page >= totalPage) {
                break;
            }
            page++;
        }
        return orders;
    }
}
