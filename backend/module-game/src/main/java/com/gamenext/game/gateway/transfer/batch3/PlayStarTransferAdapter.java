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
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * PlayStar 电子厂商 Transfer 适配器（对齐旧版 PlayStarStrategy.java：GET 协议、金额分单位换算、零硬编码 AES-CBC access_token）。
 */
@Slf4j
@Component
public class PlayStarTransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "PLAYSTAR";
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final DateTimeFormatter PS_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final DateTimeFormatter PS_DATETIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public PlayStarTransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    private String hostId(TransferContext ctx) {
        String custom = ctx.extStringFirst("hostId", "host_id");
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.merchantCode(), "hostId/merchantCode");
    }

    private String accessTokenKey(TransferContext ctx) {
        String custom = ctx.extStringFirst("accessTokenKey", "aesKey", "secretKey");
        // 彻底移除旧版 ThirdGameUtil.PLAY_STAR_KEY 硬编码密钥，全部从配置读取
        return requireConfig(ctx, StringUtils.hasText(custom) ? custom : ctx.apiSecret(), "accessTokenKey/apiSecret");
    }

    /**
     * 对齐旧版 CryptoUtils.encryptDataWithAes：AES/CBC/PKCS5Padding + 16 字节随机 IV 前置拼接 + Base64。
     */
    public static String encryptAccessToken(String plainText, String base64AesKey) {
        try {
            byte[] keyBytes = Base64.getDecoder().decode(base64AesKey);
            byte[] iv = new byte[16];
            new SecureRandom().nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keyBytes, "AES"), new IvParameterSpec(iv));
            byte[] encrypted = cipher.doFinal((plainText == null ? "" : plainText).getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);
            return Base64.getEncoder().encodeToString(combined);
        } catch (Exception ex) {
            throw new IllegalStateException("PlayStar AES-CBC access_token 加密失败: " + ex.getMessage(), ex);
        }
    }

    public static String decryptAccessToken(String cipherBase64, String base64AesKey) {
        try {
            byte[] keyBytes = Base64.getDecoder().decode(base64AesKey);
            byte[] combined = Base64.getDecoder().decode(cipherBase64);
            byte[] iv = new byte[16];
            byte[] cipherBytes = new byte[combined.length - 16];
            System.arraycopy(combined, 0, iv, 0, 16);
            System.arraycopy(combined, 16, cipherBytes, 0, cipherBytes.length);
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyBytes, "AES"), new IvParameterSpec(iv));
            return new String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new IllegalStateException("PlayStar AES-CBC access_token 解密失败: " + ex.getMessage(), ex);
        }
    }

    @Override
    public boolean registerPlayer(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return true;
        }
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("host_id", hostId(ctx));
        query.put("member_id", resolvePlayerId(ctx, userId));
        String url = ctx.requireApiGateway() + "/funds/createplayer?" + buildEncodedQueryString(query);
        ThirdHttpResponse resp = httpClient.get(url, Map.of(), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return false;
        }
        int code = root.path("status_code").asInt(-1);
        return code == 0 || code == 1;
    }

    @Override
    public BigDecimal getBalance(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return dryRunBalance(ctx);
        }
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("host_id", hostId(ctx));
        query.put("member_id", resolvePlayerId(ctx, userId));
        String url = ctx.requireApiGateway() + "/funds/getbalance?" + buildEncodedQueryString(query);
        ThirdHttpResponse resp = httpClient.get(url, Map.of(), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        if (root == null || root.path("status_code").asInt(-1) != 0) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return decimalOrZero(root, "balance").divide(HUNDRED, 4, RoundingMode.HALF_UP);
    }

    @Override
    public TransferResult deposit(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "IN");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, "/funds/deposit");
    }

    @Override
    public TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "OUT");
        }
        return performTransfer(ctx, userId, amount.abs(), orderNo, "/funds/withdraw");
    }

    private TransferResult performTransfer(TransferContext ctx, Long userId, BigDecimal amount,
                                           String orderNo, String path) {
        long cents = amount.multiply(HUNDRED).setScale(0, RoundingMode.DOWN).longValueExact();
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("host_id", hostId(ctx));
        query.put("member_id", resolvePlayerId(ctx, userId));
        query.put("txn_id", orderNo);
        query.put("amount", cents);

        String url = ctx.requireApiGateway() + path + "?" + buildEncodedQueryString(query);
        ThirdHttpResponse resp = httpClient.get(url, Map.of(), parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, "", amount, resp.error(), resp.body());
        }
        JsonNode root = parseJson(resp.body());
        if (root == null) {
            return TransferResult.pending(orderNo, "", amount, "响应无法解析", resp.body());
        }
        int code = root.path("status_code").asInt(-1);
        if (code == 0) {
            return TransferResult.ok(orderNo, orderNo, amount, "OK", resp.body());
        }
        return TransferResult.fail(orderNo, amount, "status_code=" + code, resp.body());
    }

    @Override
    public TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, BigDecimal.ZERO, "CHECK");
        }
        // 修复旧版无参 type 重载直接返回 false 的问题，依次探测 deposit(0) / withdraw(1)
        String hId = hostId(ctx);
        String playerId = resolvePlayerId(ctx, userId);
        for (int type : new int[]{0, 1}) {
            Map<String, Object> query = new LinkedHashMap<>();
            query.put("host_id", hId);
            query.put("member_id", playerId);
            query.put("type", type);
            query.put("txn_id", orderNo);
            String url = ctx.requireApiGateway() + "/funds/log?" + buildEncodedQueryString(query);
            ThirdHttpResponse resp = httpClient.get(url, Map.of(), parseProxy(ctx));
            if (resp.error() != null) {
                return TransferResult.pending(orderNo, "", BigDecimal.ZERO, resp.error(), resp.body());
            }
            JsonNode root = parseJson(resp.body());
            if (root != null && root.isArray() && !root.isEmpty()) {
                return TransferResult.ok(orderNo, orderNo, BigDecimal.ZERO, "OK", resp.body());
            }
        }
        return TransferResult.fail(orderNo, BigDecimal.ZERO, "未查询到转账记录", "");
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        String playerId = resolvePlayerId(ctx, userId);
        String token = encryptAccessToken(playerId, accessTokenKey(ctx));
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("host_id", hostId(ctx));
        query.put("game_id", stripProviderPrefix(gameCode));
        query.put("subgame_id", playerId);
        query.put("lang", ctx.lang());
        query.put("access_token", token);
        String base = StringUtils.hasText(ctx.gameUrl()) ? ctx.gameUrl() : ctx.requireApiGateway();
        return base + "/launch?" + buildEncodedQueryString(query);
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("PSS-ON-00001", "777", "SLOT", ""),
                    buildCatalogItem("PSS-ON-00018", "China Empress", "SLOT", ""),
                    buildCatalogItem("PSS-ON-00038", "Fortune Bull", "SLOT", "")
            );
        }
        String base = StringUtils.hasText(ctx.gameUrl()) ? ctx.gameUrl() : ctx.requireApiGateway();
        String url = base + "/feed/gamelist?host_id=" + encodeUrl(hostId(ctx));
        ThirdHttpResponse resp = httpClient.get(url, Map.of(), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        List<ThirdGameCatalogItem> items = new ArrayList<>();
        if (root == null || !root.isArray()) {
            return items;
        }
        for (JsonNode game : root) {
            String gameId = textOrDefault(game, "game_id", "");
            if (!StringUtils.hasText(gameId)) {
                continue;
            }
            JsonNode nameNode = game.path("game_name");
            String name = textOrDefault(nameNode, "en-US", textOrDefault(nameNode, "zh-CN", gameId));
            items.add(buildCatalogItem(gameId, name, "SLOT", ""));
        }
        return items;
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        int offsetHours = ctx.extInt("offsetHours", 0);
        String startStr = start.plusHours(offsetHours).format(PS_TIME_FMT);
        String endStr = end.plusHours(offsetHours).format(PS_TIME_FMT);
        String recordBase = StringUtils.hasText(ctx.recordUrl()) ? ctx.recordUrl() : ctx.requireApiGateway();

        Map<String, Object> query = new LinkedHashMap<>();
        query.put("host_id", hostId(ctx));
        query.put("start_dtm", startStr);
        query.put("end_dtm", endStr);
        String url = recordBase + "/feed/gamehistory?" + buildEncodedQueryString(query);
        ThirdHttpResponse resp = httpClient.get(url, Map.of(), parseProxy(ctx));
        JsonNode root = parseJson(resp.body());
        List<ThirdGameOrderItem> orders = new ArrayList<>();
        if (root == null || !root.isObject() || root.isEmpty()) {
            return orders;
        }
        // 外层：日期 -> 内层：玩家ID -> 注单数组
        Iterator<Map.Entry<String, JsonNode>> dateIt = root.fields();
        while (dateIt.hasNext()) {
            JsonNode dayObj = dateIt.next().getValue();
            if (dayObj == null || !dayObj.isObject()) {
                continue;
            }
            Iterator<Map.Entry<String, JsonNode>> playerIt = dayObj.fields();
            while (playerIt.hasNext()) {
                Map.Entry<String, JsonNode> playerEntry = playerIt.next();
                Long userId = ctx.extractUserId(playerEntry.getKey());
                JsonNode records = playerEntry.getValue();
                if (userId == null || records == null || !records.isArray()) {
                    continue;
                }
                for (JsonNode n : records) {
                    String sn = textOrDefault(n, "sn", "");
                    if (!StringUtils.hasText(sn)) {
                        continue;
                    }
                    BigDecimal bet = decimalOrZero(n, "bet").abs().divide(HUNDRED, 4, RoundingMode.HALF_UP);
                    BigDecimal win = decimalOrZero(n, "win").max(BigDecimal.ZERO).divide(HUNDRED, 4, RoundingMode.HALF_UP);
                    String gid = textOrDefault(n, "gid", "UNKNOWN");
                    String sTm = textOrDefault(n, "s_tm", "");
                    String tm = textOrDefault(n, "tm", "");
                    LocalDateTime betTime = parsePsDateTime(sTm, end);
                    LocalDateTime settleTime = end;
                    if (StringUtils.hasText(sTm) && StringUtils.hasText(tm)) {
                        String datePart = sTm.split(" ")[0];
                        settleTime = parsePsDateTime(datePart + " " + tm, betTime);
                    }
                    orders.add(ThirdGameOrderItem.builder()
                            .roundOrderNo("PS_" + sn)
                            .externalRoundId(sn)
                            .externalTxId(sn)
                            .userId(userId)
                            .gameCode(normalizeGameCode(gid))
                            .betAmount(bet)
                            .validBetAmount(bet)
                            .winAmount(win)
                            .outcome(win.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE")
                            .currency(ctx.currency())
                            .betTime(betTime)
                            .settleTime(settleTime)
                            .rawPayload(n.toString())
                            .build());
                }
            }
        }
        return orders;
    }

    private static LocalDateTime parsePsDateTime(String text, LocalDateTime fallback) {
        if (!StringUtils.hasText(text)) {
            return fallback;
        }
        try {
            return LocalDateTime.parse(text.trim(), PS_DATETIME_FMT);
        } catch (Exception ignored) {
            return fallback;
        }
    }
}
