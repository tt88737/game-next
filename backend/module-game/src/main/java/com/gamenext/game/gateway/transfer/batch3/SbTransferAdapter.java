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
import java.util.Map;

/**
 * 沙巴体育（SABA/SB）厂商 Transfer 适配器（对齐旧版 SBStrategy.java：Form 提交 + version_key 游标拉单）。
 */
@Slf4j
@Component
public class SbTransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "SB";
    private static final int BATCH_LIMIT = 500;

    public SbTransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    private String vendorId(TransferContext ctx) {
        String custom = ctx.extStringFirst("vendorId", "vendor_id");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.apiSecret(), "vendorId/apiSecret");
    }

    private String operatorId(TransferContext ctx) {
        String custom = ctx.extStringFirst("operatorId", "operator_id");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.merchantCode(), "operatorId/merchantCode");
    }

    private int walletId(TransferContext ctx) {
        return ctx.extInt("walletId", 1);
    }

    private String sabaMemberId(TransferContext ctx, Long userId) {
        return operatorId(ctx) + "_" + resolvePlayerId(ctx, userId);
    }

    private Long extractSabaUserId(TransferContext ctx, String vendorMemberId) {
        if (!StringUtils.hasText(vendorMemberId)) {
            return null;
        }
        String opPrefix = operatorId(ctx) + "_";
        String raw = vendorMemberId.trim();
        if (raw.startsWith(opPrefix)) {
            raw = raw.substring(opPrefix.length());
        }
        return ctx.extractUserId(raw);
    }

    @Override
    public boolean registerPlayer(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return true;
        }
        String opId = operatorId(ctx);
        String memberId = sabaMemberId(ctx, userId);
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("vendor_id", vendorId(ctx));
        form.put("vendor_member_id", memberId);
        form.put("username", memberId);
        form.put("operatorId", opId);
        form.put("currency", ctx.currency());
        form.put("oddstype", ctx.extString("oddsType", "3"));
        form.put("maxtransfer", ctx.extInt("maxTransfer", 999999999));
        form.put("mintransfer", ctx.extInt("minTransfer", 0));

        String url = ctx.requireApiGateway() + "/CreateMember";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return false;
        }
        int code = root.path("error_code").asInt(-1);
        // 0 成功，2/6 已存在
        return code == 0 || code == 2 || code == 6;
    }

    @Override
    public BigDecimal getBalance(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return dryRunBalance(ctx);
        }
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("vendor_id", vendorId(ctx));
        form.put("vendor_member_ids", sabaMemberId(ctx, userId));
        form.put("wallet_id", walletId(ctx));

        String url = ctx.requireApiGateway() + "/CheckUserBalance";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || root.path("error_code").asInt(-1) != 0) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        JsonNode data = root.path("Data");
        if (!data.isArray() || data.isEmpty()) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return decimalOrZero(data.get(0), "balance");
    }

    @Override
    public TransferResult deposit(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "IN");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, 1);
    }

    @Override
    public TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "OUT");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, 0);
    }

    private TransferResult performTransfer(TransferContext ctx, Long userId, BigDecimal amount,
                                           String orderNo, int direction) {
        BigDecimal scaled = amount.setScale(2, RoundingMode.DOWN);
        String vendorTransId = operatorId(ctx) + "_" + orderNo;
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("vendor_id", vendorId(ctx));
        form.put("vendor_member_id", sabaMemberId(ctx, userId));
        form.put("vendor_trans_id", vendorTransId);
        form.put("amount", scaled.toPlainString());
        form.put("currency", ctx.currency());
        form.put("direction", direction);
        form.put("wallet_id", walletId(ctx));

        String url = ctx.requireApiGateway() + "/FundTransfer";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, vendorTransId, scaled, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, vendorTransId, scaled, "响应无法解析", resp.body());
        }
        int code = root.path("error_code").asInt(-1);
        if (code == 0) {
            String extTxId = root.path("Data").path("trans_id").asText(vendorTransId);
            return TransferResult.ok(orderNo, extTxId, scaled, "OK", resp.body());
        }
        if (code == 1) {
            int status = root.path("Data").path("status").asInt(-1);
            if (status == 2) {
                return TransferResult.pending(orderNo, vendorTransId, scaled, "Pending", resp.body());
            }
            if (status == 0) {
                return TransferResult.ok(orderNo, vendorTransId, scaled, "OK", resp.body());
            }
        }
        return TransferResult.fail(orderNo, scaled, root.path("message").asText("error_code=" + code), resp.body());
    }

    @Override
    public TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, BigDecimal.ZERO, "CHECK");
        }
        String vendorTransId = operatorId(ctx) + "_" + orderNo;
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("vendor_id", vendorId(ctx));
        form.put("vendor_trans_id", vendorTransId);
        form.put("wallet_id", walletId(ctx));

        String url = ctx.requireApiGateway() + "/CheckFundTransfer";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, vendorTransId, BigDecimal.ZERO, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, vendorTransId, BigDecimal.ZERO, "查单响应为空", resp.body());
        }
        int code = root.path("error_code").asInt(-1);
        int status = root.path("Data").path("status").asInt(-1);
        if (code == 0 && status == 0) {
            return TransferResult.ok(orderNo, vendorTransId, BigDecimal.ZERO, "OK", resp.body());
        }
        // 移除旧版递归 + Thread.sleep(9000) 阻塞线程的做法，改为直接返回 PENDING 由上游任务重试
        if ((code == 1 || code == 3) && status == 2) {
            return TransferResult.pending(orderNo, vendorTransId, BigDecimal.ZERO, "Pending", resp.body());
        }
        return TransferResult.fail(orderNo, BigDecimal.ZERO, root.path("message").asText("error_code=" + code), resp.body());
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        int platform = StringUtils.hasText(device)
                && ("H5".equalsIgnoreCase(device) || "MOBILE".equalsIgnoreCase(device)) ? 2 : 1;
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("vendor_id", vendorId(ctx));
        form.put("platform", platform);
        form.put("vendor_member_id", sabaMemberId(ctx, userId));

        String url = ctx.requireApiGateway() + "/GetSabaUrl";
        ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || root.path("error_code").asInt(-1) != 0) {
            return "";
        }
        return root.path("Data").asText("");
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("SABA_SPORTS", "SABA Sportsbook", "SPORTS", "")
            );
        }
        // 旧版沙巴无游戏目录同步接口
        return List.of();
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        long versionKey = parseCursorLong(cursor);
        String vId = vendorId(ctx);
        String url = ctx.requireApiGateway() + "/GetBetDetail";
        List<ThirdGameOrderItem> orders = new ArrayList<>();
        int maxLoops = ctx.extInt("maxPullLoops", 10);
        for (int loop = 0; loop < maxLoops; loop++) {
            Map<String, Object> form = new LinkedHashMap<>();
            form.put("vendor_id", vId);
            form.put("version_key", versionKey);

            ThirdHttpResponse resp = httpClient.postForm(url, Map.of(), form, parseProxy(ctx));
            JsonNode root = parseJson(resp.body());
            if (root == null || root.path("error_code").asInt(-1) != 0) {
                break;
            }
            JsonNode data = root.path("Data");
            long nextKey = data.path("last_version_key").asLong(versionKey);
            JsonNode details = data.path("BetDetails");
            if (!details.isArray() || details.isEmpty()) {
                if (nextKey == versionKey) {
                    break;
                }
                versionKey = nextKey;
                continue;
            }
            for (JsonNode n : details) {
                String status = textOrDefault(n, "ticket_status", "");
                if ("waiting".equalsIgnoreCase(status) || "running".equalsIgnoreCase(status)) {
                    continue;
                }
                Long userId = extractSabaUserId(ctx, textOrDefault(n, "vendor_member_id", ""));
                if (userId == null) {
                    continue;
                }
                String transId = textOrDefault(n, "trans_id", "");
                if (!StringUtils.hasText(transId)) {
                    continue;
                }
                BigDecimal stake = decimalOrZero(n, "stake").abs();
                BigDecimal winLost = decimalOrZero(n, "winlost_amount");
                BigDecimal award = winLost.add(stake).max(BigDecimal.ZERO);
                String outcome = resolveOutcome(status, award);
                BigDecimal validBet = ("CANCELLED".equals(outcome) || "VOID".equals(outcome))
                        ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP) : stake;
                orders.add(ThirdGameOrderItem.builder()
                        .roundOrderNo("SB_" + transId)
                        .externalRoundId(transId)
                        .externalTxId(transId)
                        .userId(userId)
                        .gameCode(normalizeGameCode("SABA_SPORTS"))
                        .betAmount(stake)
                        .validBetAmount(validBet)
                        .winAmount(award)
                        .outcome(outcome)
                        .currency(ctx.currency())
                        .betTime(parseEpochOrIso(n.get("transaction_time"), end))
                        .settleTime(parseEpochOrIso(n.get("settlement_time"), end))
                        .rawPayload(n.toString())
                        .build());
            }
            versionKey = nextKey;
            if (details.size() < BATCH_LIMIT) {
                break;
            }
        }
        return orders;
    }

    private static long parseCursorLong(String cursor) {
        if (!StringUtils.hasText(cursor)) {
            return 0L;
        }
        try {
            return Long.parseLong(cursor.trim());
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    private static String resolveOutcome(String status, BigDecimal award) {
        if ("void".equalsIgnoreCase(status)) {
            return "VOID";
        }
        if ("refund".equalsIgnoreCase(status) || "reject".equalsIgnoreCase(status)) {
            return "CANCELLED";
        }
        return award.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE";
    }
}
