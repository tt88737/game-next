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

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MP 棋牌 Transfer 适配器（对齐旧版 MPChessStrategy.java：AES/ECB/PKCS5Padding 参数加密 + MD5 key 签名，零硬编码与零 BC 依赖）。
 */
@Slf4j
@Component
public class MpChessTransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "MP_CHESS";

    public MpChessTransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    private String agentId(TransferContext ctx) {
        String custom = ctx.extStringFirst("agentId", "agent_id", "agent");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.merchantCode(), "agentId/merchantCode");
    }

    private String aesKey(TransferContext ctx) {
        // 兼容旧版 MpChessOption.desKey（实际为 AES 密钥）
        String custom = ctx.extStringFirst("aesKey", "desKey", "encryptKey");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.appId(), "aesKey/desKey/appId");
    }

    private String md5Key(TransferContext ctx) {
        String custom = ctx.extStringFirst("md5Key", "signKey", "secretKey");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.apiSecret(), "md5Key/apiSecret");
    }

    /**
     * 对齐旧版 AesUtil.encrypt (AES/ECB/PKCS7Padding，与 JDK AES/ECB/PKCS5Padding 在 16 字节块上完全等价) + Base64。
     */
    public static String encryptParam(String plainText, String key) {
        try {
            Cipher cipher = Cipher.getInstance("AES/ECB/PKCS5Padding");
            SecretKeySpec keySpec = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "AES");
            cipher.init(Cipher.ENCRYPT_MODE, keySpec);
            byte[] encrypted = cipher.doFinal((plainText == null ? "" : plainText).getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(encrypted);
        } catch (Exception ex) {
            throw new IllegalStateException("MP_CHESS AES 加密失败: " + ex.getMessage(), ex);
        }
    }

    public static String decryptParam(String cipherBase64, String key) {
        try {
            Cipher cipher = Cipher.getInstance("AES/ECB/PKCS5Padding");
            SecretKeySpec keySpec = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "AES");
            cipher.init(Cipher.DECRYPT_MODE, keySpec);
            byte[] decoded = Base64.getDecoder().decode(cipherBase64);
            return new String(cipher.doFinal(decoded), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new IllegalStateException("MP_CHESS AES 解密失败: " + ex.getMessage(), ex);
        }
    }

    /**
     * MP 棋牌 MD5 签名：MD5(agentId + timestamp + md5Key) 小写十六进制。
     */
    public static String computeKey(String agentId, long timestamp, String md5Key) {
        return md5Hex((agentId == null ? "" : agentId) + timestamp + (md5Key == null ? "" : md5Key));
    }

    private String buildSignedUrl(TransferContext ctx, String baseUrl, Map<String, Object> params) {
        String agent = agentId(ctx);
        String paramStr = buildQueryString(params);
        String encrypted = encryptParam(paramStr, aesKey(ctx));
        long ts = System.currentTimeMillis();
        String key = computeKey(agent, ts, md5Key(ctx));
        return baseUrl + "?agent=" + encodeUrl(agent)
                + "&timestamp=" + ts
                + "&param=" + encodeUrl(encrypted)
                + "&key=" + key;
    }

    @Override
    public boolean registerPlayer(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return true;
        }
        // 旧版通过 s=0 登录自动建号
        return StringUtils.hasText(launchGame(ctx, userId, "0", "REAL", "H5", ""));
    }

    @Override
    public BigDecimal getBalance(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return dryRunBalance(ctx);
        }
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("s", 7);
        params.put("account", resolvePlayerId(ctx, userId));
        String url = buildSignedUrl(ctx, ctx.requireApiGateway(), params);
        ThirdHttpResponse resp = httpClient.get(url, Map.of(), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        JsonNode d = root.path("d");
        if (d.path("code").asInt(-1) != 0) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return decimalOrZero(d, "totalMoney");
    }

    @Override
    public TransferResult deposit(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "IN");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, 2);
    }

    @Override
    public TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "OUT");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, 3);
    }

    private TransferResult performTransfer(TransferContext ctx, Long userId, BigDecimal amount,
                                           String orderNo, int sAction) {
        BigDecimal scaled = amount.setScale(2, RoundingMode.DOWN);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("s", sAction);
        params.put("account", resolvePlayerId(ctx, userId));
        params.put("money", scaled.toPlainString());
        params.put("orderid", orderNo);

        String url = buildSignedUrl(ctx, ctx.requireApiGateway(), params);
        ThirdHttpResponse resp = httpClient.get(url, Map.of(), parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", scaled, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", scaled, "响应无法解析", resp.body());
        }
        int code = root.path("d").path("code").asInt(-1);
        if (code == 0) {
            return TransferResult.ok(orderNo, orderNo, scaled, "OK", resp.body());
        }
        return TransferResult.fail(orderNo, scaled, "d.code=" + code, resp.body());
    }

    @Override
    public TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, BigDecimal.ZERO, "CHECK");
        }
        // 修复旧版 checkOrder 中 code != 0 && status != 0 的逻辑缺陷与 checkTransferStatus 恒 false
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("s", 4);
        params.put("orderid", orderNo);
        String url = buildSignedUrl(ctx, ctx.requireApiGateway(), params);
        ThirdHttpResponse resp = httpClient.get(url, Map.of(), parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", BigDecimal.ZERO, "查单响应为空", resp.body());
        }
        JsonNode d = root.path("d");
        int code = d.path("code").asInt(-1);
        int status = d.path("status").asInt(-1);
        if (code == 0 && status == 0) {
            return TransferResult.ok(orderNo, orderNo, BigDecimal.ZERO, "OK", resp.body());
        }
        if (code == 0 && status == 1) {
            return TransferResult.pending(orderNo, orderNo, BigDecimal.ZERO, "Processing", resp.body());
        }
        return TransferResult.fail(orderNo, BigDecimal.ZERO, "d.code=" + code + ",status=" + status, resp.body());
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        String playerId = resolvePlayerId(ctx, userId);
        String agent = agentId(ctx);
        String kindId = stripProviderPrefix(gameCode);
        if (!StringUtils.hasText(kindId)) {
            kindId = "0";
        }
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("s", 0);
        params.put("account", playerId);
        params.put("money", 0);
        params.put("orderid", agent + System.currentTimeMillis() + playerId);
        params.put("ip", ctx.extString("clientIp", "127.0.0.1"));
        params.put("lineCode", ctx.extString("lineCode", ctx.getMemberPrefix()));
        params.put("KindID", kindId);

        String url = buildSignedUrl(ctx, ctx.requireApiGateway(), params);
        ThirdHttpResponse resp = httpClient.get(url, Map.of(), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return "";
        }
        JsonNode d = root.path("d");
        if (d.path("code").asInt(-1) != 0) {
            return "";
        }
        String gameUrl = d.path("url").asText("");
        if (!StringUtils.hasText(gameUrl)) {
            return "";
        }
        return gameUrl + "&lang=" + encodeUrl(ctx.lang());
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("0", "MP Chess Lobby", "CHESS", ""),
                    buildCatalogItem("220", "Teen Patti", "CHESS", ""),
                    buildCatalogItem("620", "Texas Holdem", "CHESS", "")
            );
        }
        // 旧版 MPChess 无游戏目录同步接口
        return List.of();
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        String recordBase = StringUtils.hasText(ctx.recordUrl()) ? ctx.recordUrl() : ctx.requireApiGateway();
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("s", 6);
        params.put("startTime", start.toInstant(ZoneOffset.UTC).toEpochMilli());
        params.put("endTime", end.toInstant(ZoneOffset.UTC).toEpochMilli());

        String url = buildSignedUrl(ctx, recordBase, params);
        ThirdHttpResponse resp = httpClient.get(url, Map.of(), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        List<ThirdGameOrderItem> orders = new ArrayList<>();
        if (root == null) {
            return orders;
        }
        JsonNode d = root.path("d");
        int code = d.path("code").asInt(-1);
        if (code != 0) {
            // code=16 表示无数据
            return orders;
        }
        JsonNode list = d.path("list");
        JsonNode gameIds = list.path("GameID");
        if (!gameIds.isArray() || gameIds.isEmpty()) {
            return orders;
        }
        JsonNode accounts = list.path("Accounts");
        JsonNode kindIds = list.path("KindID");
        JsonNode serverIds = list.path("ServerID");
        JsonNode allBets = list.path("AllBet");
        JsonNode profits = list.path("Profit");
        JsonNode startTimes = list.path("GameStartTime");
        JsonNode endTimes = list.path("GameEndTime");

        for (int i = 0; i < gameIds.size(); i++) {
            String account = accounts.path(i).asText("");
            Long userId = ctx.extractUserId(account);
            if (userId == null) {
                continue;
            }
            String gameId = gameIds.path(i).asText("");
            if (!StringUtils.hasText(gameId)) {
                continue;
            }
            String kindId = kindIds.path(i).asText("0");
            String roundId = serverIds.path(i).asText(gameId);
            BigDecimal bet = parseDecimalNode(allBets.path(i)).abs();
            BigDecimal profit = parseDecimalNode(profits.path(i));
            BigDecimal award = profit.add(bet).max(BigDecimal.ZERO);
            orders.add(ThirdGameOrderItem.builder()
                    .roundOrderNo("MP_" + gameId)
                    .externalRoundId(roundId)
                    .externalTxId(gameId)
                    .userId(userId)
                    .gameCode(normalizeGameCode(kindId))
                    .betAmount(bet)
                    .validBetAmount(bet)
                    .winAmount(award)
                    .outcome(award.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE")
                    .currency(ctx.currency())
                    .betTime(parseEpochOrIso(startTimes.path(i), end))
                    .settleTime(parseEpochOrIso(endTimes.path(i), end))
                    .rawPayload(gameId)
                    .build());
        }
        return orders;
    }

    private static BigDecimal parseDecimalNode(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode() || !StringUtils.hasText(node.asText())) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        try {
            return new BigDecimal(node.asText().trim()).setScale(4, RoundingMode.HALF_UP);
        } catch (NumberFormatException ignored) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
    }
}
