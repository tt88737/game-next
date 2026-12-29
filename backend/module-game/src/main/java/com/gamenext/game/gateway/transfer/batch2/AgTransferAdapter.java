package com.gamenext.game.gateway.transfer.batch2;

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
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * AG (Asia Gaming) Transfer 适配器：
 * 合并旧版 AGStrategy（电子 /getslotorders_ex.xml、捕鱼 /gethunterorders.xml）
 * 与 AGVideoStrategy（真人视讯 /getorders.xml），统一 DES+MD5 签名与两阶段转账确认，零硬编码密钥。
 */
@Slf4j
@Component
public class AgTransferAdapter extends AbstractTransferGameAdapter {

    public static final String PROVIDER_CODE = "AG";
    public static final String AG_PARAM_SEPARATOR = "/\\\\\\\\/";
    private static final DateTimeFormatter AG_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int DEFAULT_PER_PAGE = 500;
    private static final int MAX_QOS_RETRY = 3;

    public AgTransferAdapter(ThirdHttpClient httpClient, ObjectMapper objectMapper) {
        super(httpClient, objectMapper);
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    /**
     * 对齐旧版 ThirdGameUtil.convertToAGString：按插入顺序以 "/\\\\/" 拼接 k=v。
     */
    public static String buildAgParamString(Map<String, ?> params) {
        if (params == null || params.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, ?> entry : params.entrySet()) {
            if (!StringUtils.hasText(entry.getKey()) || entry.getValue() == null) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(AG_PARAM_SEPARATOR);
            }
            sb.append(entry.getKey()).append('=').append(entry.getValue());
        }
        return sb.toString();
    }

    /**
     * 对齐旧版 ThirdGameUtil.agEnDes：DES/ECB/PKCS5Padding 加密后标准 Base64 编码。
     */
    public static String encryptDesBase64(String plainText, String desKey) {
        if (!StringUtils.hasText(desKey)) {
            throw new IllegalArgumentException("AG encryptKey 不能为空");
        }
        byte[] rawKey = desKey.getBytes(StandardCharsets.UTF_8);
        if (rawKey.length < 8) {
            throw new IllegalArgumentException("AG encryptKey 长度至少 8 字节");
        }
        byte[] keyBytes = new byte[8];
        System.arraycopy(rawKey, 0, keyBytes, 0, 8);
        try {
            Cipher cipher = Cipher.getInstance("DES/ECB/PKCS5Padding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keyBytes, "DES"));
            byte[] encrypted = cipher.doFinal((plainText == null ? "" : plainText).getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(encrypted);
        } catch (Exception ex) {
            throw new IllegalStateException("AG DES 加密失败: " + ex.getMessage(), ex);
        }
    }

    /**
     * 对齐旧版 ThirdGameUtil.agEnDes 的对应解密（用于协议单测校验）。
     */
    public static String decryptDesBase64(String cipherBase64, String desKey) {
        byte[] rawKey = desKey.getBytes(StandardCharsets.UTF_8);
        if (rawKey.length < 8) {
            throw new IllegalArgumentException("AG encryptKey 长度至少 8 字节");
        }
        byte[] keyBytes = new byte[8];
        System.arraycopy(rawKey, 0, keyBytes, 0, 8);
        try {
            Cipher cipher = Cipher.getInstance("DES/ECB/PKCS5Padding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyBytes, "DES"));
            byte[] decoded = Base64.getDecoder().decode(cipherBase64);
            return new String(cipher.doFinal(decoded), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new IllegalStateException("AG DES 解密失败: " + ex.getMessage(), ex);
        }
    }

    /**
     * 业务接口签名：md5Hex(encryptedParams + md5Key)。
     */
    public static String signBusinessParams(String encryptedParams, String md5Key) {
        return md5Hex((encryptedParams == null ? "" : encryptedParams) + (md5Key == null ? "" : md5Key));
    }

    /**
     * 拉单接口签名：按参数插入顺序拼接参数值（无分隔符）+ md5Key 后计算 MD5 小写十六进制。
     */
    public static String signOrderParams(Map<String, ?> params, String md5Key) {
        StringBuilder sb = new StringBuilder();
        if (params != null) {
            for (Object value : params.values()) {
                if (value != null) {
                    sb.append(value);
                }
            }
        }
        sb.append(md5Key == null ? "" : md5Key);
        return md5Hex(sb.toString());
    }

    private String cAgent(TransferContext ctx) {
        String val = ctx.extStringFirst("cAgent", "cagent", "agentCode");
        if (!StringUtils.hasText(val)) {
            val = StringUtils.hasText(ctx.merchantCode()) ? ctx.merchantCode() : ctx.appId();
        }
        return requireConfig(ctx, val, "cAgent");
    }

    private String encryptKey(TransferContext ctx) {
        String val = ctx.extStringFirst("encryptKey", "desKey");
        return requireConfig(ctx, StringUtils.hasText(val) ? val : ctx.apiSecret(), "encryptKey");
    }

    private String md5Key(TransferContext ctx) {
        String val = ctx.extStringFirst("md5Key", "signKey");
        if (!StringUtils.hasText(val)) {
            val = StringUtils.hasText(ctx.callbackSecret()) ? ctx.callbackSecret() : ctx.apiSecret();
        }
        return requireConfig(ctx, val, "md5Key");
    }

    private Map<String, String> commonHeaders(String agent) {
        return Map.of("User-Agent", "WEB_LIB_GI_" + agent);
    }

    private Map<String, Object> buildSignedForm(Map<String, Object> businessParams, TransferContext ctx) {
        String raw = buildAgParamString(businessParams);
        String encrypted = encryptDesBase64(raw, encryptKey(ctx));
        String key = signBusinessParams(encrypted, md5Key(ctx));
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("params", encrypted);
        form.put("key", key);
        return form;
    }

    private String generateSid(String agent) {
        long ts = System.currentTimeMillis() % 10_000_000_000_000L;
        int rand = ThreadLocalRandom.current().nextInt(0, 1000);
        return agent + String.format("%016d", ts * 1000L + rand);
    }

    private String mapLiveGameCode(String gameType) {
        if (!StringUtils.hasText(gameType)) {
            return "UNKNOWN";
        }
        return switch (gameType.trim().toUpperCase()) {
            case "DT" -> "15";
            case "NN" -> "32";
            case "BAC" -> "33";
            case "ZJH" -> "36";
            default -> gameType.trim();
        };
    }

    @Override
    public boolean registerPlayer(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return true;
        }
        String agent = cAgent(ctx);
        String playerId = resolvePlayerId(ctx, userId);
        Map<String, Object> param = new LinkedHashMap<>();
        param.put("cagent", agent);
        param.put("loginname", playerId);
        param.put("method", "lg");
        param.put("actype", "1");
        param.put("password", playerId);
        param.put("cur", ctx.currency());

        String url = ctx.requireApiGateway() + "/doBusiness.do";
        ThirdHttpResponse resp = httpClient.postForm(url, commonHeaders(agent), buildSignedForm(param, ctx), parseProxy(ctx));
        Document doc = parseXmlDocument(resp.body());
        if (doc == null) {
            return false;
        }
        String msg = readXmlAttrOrTag(doc, "result", "msg");
        return !StringUtils.hasText(msg);
    }

    @Override
    public BigDecimal getBalance(TransferContext ctx, Long userId) {
        if (isDryRun(ctx)) {
            return dryRunBalance(ctx);
        }
        String agent = cAgent(ctx);
        String playerId = resolvePlayerId(ctx, userId);
        Map<String, Object> param = new LinkedHashMap<>();
        param.put("cagent", agent);
        param.put("loginname", playerId);
        param.put("method", "gb");
        param.put("actype", "1");
        param.put("password", playerId);
        param.put("cur", ctx.currency());

        String url = ctx.requireApiGateway() + "/doBusiness.do";
        ThirdHttpResponse resp = httpClient.postForm(url, commonHeaders(agent), buildSignedForm(param, ctx), parseProxy(ctx));
        Document doc = parseXmlDocument(resp.body());
        if (doc == null) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        String msg = readXmlAttrOrTag(doc, "result", "msg");
        if (StringUtils.hasText(msg)) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return parseDecimalSafe(readXmlAttrOrTag(doc, "result", "info"));
    }

    @Override
    public TransferResult deposit(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "IN");
        }
        return executeTransfer(ctx, userId, amount.abs(), orderNo, "IN");
    }

    @Override
    public TransferResult withdraw(TransferContext ctx, Long userId, BigDecimal amount, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, amount, "OUT");
        }
        return executeTransfer(ctx, userId, amount.abs(), orderNo, "OUT");
    }

    private TransferResult executeTransfer(TransferContext ctx, Long userId, BigDecimal amount, String orderNo, String type) {
        String agent = cAgent(ctx);
        String playerId = resolvePlayerId(ctx, userId);
        String billNo = StringUtils.hasText(orderNo) ? orderNo.trim() : generateSid(agent);
        BigDecimal credit = amount.setScale(2, RoundingMode.HALF_UP);
        String url = ctx.requireApiGateway() + "/doBusiness.do";

        // 第一步：tc 预备转账
        Map<String, Object> tcParam = new LinkedHashMap<>();
        tcParam.put("cagent", agent);
        tcParam.put("loginname", playerId);
        tcParam.put("method", "tc");
        tcParam.put("billno", billNo);
        tcParam.put("type", type);
        tcParam.put("credit", credit.toPlainString());
        tcParam.put("actype", "1");
        tcParam.put("cur", ctx.currency());

        ThirdHttpResponse tcResp = httpClient.postForm(url, commonHeaders(agent), buildSignedForm(tcParam, ctx), parseProxy(ctx));
        if (tcResp.error() != null) {
            return TransferResult.pending(billNo, billNo, credit, tcResp.error(), tcResp.body());
        }
        Document tcDoc = parseXmlDocument(tcResp.body());
        if (tcDoc == null) {
            return TransferResult.pending(billNo, billNo, credit, "AG 预转响应XML解析失败", tcResp.body());
        }
        String tcMsg = readXmlAttrOrTag(tcDoc, "result", "msg");
        if (StringUtils.hasText(tcMsg)) {
            return TransferResult.fail(billNo, credit, tcMsg, tcResp.body());
        }

        // 第二步：tcc 转账确认 (flag=1)
        Map<String, Object> tccParam = new LinkedHashMap<>();
        tccParam.put("cagent", agent);
        tccParam.put("loginname", playerId);
        tccParam.put("method", "tcc");
        tccParam.put("billno", billNo);
        tccParam.put("type", type);
        tccParam.put("credit", credit.toPlainString());
        tccParam.put("actype", "1");
        tccParam.put("flag", "1");
        tccParam.put("cur", ctx.currency());

        ThirdHttpResponse tccResp = httpClient.postForm(url, commonHeaders(agent), buildSignedForm(tccParam, ctx), parseProxy(ctx));
        if (tccResp.error() != null) {
            return TransferResult.pending(billNo, billNo, credit, tccResp.error(), tccResp.body());
        }
        Document tccDoc = parseXmlDocument(tccResp.body());
        if (tccDoc == null) {
            return TransferResult.pending(billNo, billNo, credit, "AG 转账确认响应XML解析失败", tccResp.body());
        }
        String tccMsg = readXmlAttrOrTag(tccDoc, "result", "msg");
        if (StringUtils.hasText(tccMsg)) {
            return TransferResult.fail(billNo, credit, tccMsg, tccResp.body());
        }

        // 第三步：qos 校验订单终态
        TransferResult checked = queryOrderStatus(ctx, billNo, 1);
        checked.setAmount(credit);
        return checked;
    }

    @Override
    public TransferResult checkTransfer(TransferContext ctx, Long userId, String orderNo) {
        if (isDryRun(ctx)) {
            return dryRunTransfer(orderNo, BigDecimal.ZERO, "CHECK");
        }
        return queryOrderStatus(ctx, orderNo, 1);
    }

    private TransferResult queryOrderStatus(TransferContext ctx, String orderNo, int attempt) {
        String agent = cAgent(ctx);
        Map<String, Object> param = new LinkedHashMap<>();
        param.put("cagent", agent);
        param.put("billno", orderNo);
        param.put("method", "qos");
        param.put("actype", "1");
        param.put("cur", ctx.currency());

        String url = ctx.requireApiGateway() + "/doBusiness.do";
        ThirdHttpResponse resp = httpClient.postForm(url, commonHeaders(agent), buildSignedForm(param, ctx), parseProxy(ctx));
        if (resp.error() != null) {
            return TransferResult.pending(orderNo, orderNo, BigDecimal.ZERO, resp.error(), resp.body());
        }
        Document doc = parseXmlDocument(resp.body());
        if (doc == null) {
            return TransferResult.pending(orderNo, orderNo, BigDecimal.ZERO, "AG 查单响应XML解析失败", resp.body());
        }
        String msg = readXmlAttrOrTag(doc, "result", "msg");
        if (!StringUtils.hasText(msg)) {
            return TransferResult.ok(orderNo, orderNo, BigDecimal.ZERO, "OK", resp.body());
        }
        if (msg.contains("network_error")) {
            if (attempt < MAX_QOS_RETRY) {
                return queryOrderStatus(ctx, orderNo, attempt + 1);
            }
            return TransferResult.pending(orderNo, orderNo, BigDecimal.ZERO, msg, resp.body());
        }
        return TransferResult.fail(orderNo, BigDecimal.ZERO, msg, resp.body());
    }

    @Override
    public String launchGame(TransferContext ctx, Long userId, String gameCode, String mode, String device, String returnUrl) {
        if (isDryRun(ctx)) {
            return dryRunLaunchUrl(ctx, userId, gameCode, mode, device);
        }
        String agent = cAgent(ctx);
        String playerId = resolvePlayerId(ctx, userId);
        Map<String, Object> param = new LinkedHashMap<>();
        param.put("cagent", agent);
        param.put("loginname", playerId);
        param.put("actype", "DEMO".equalsIgnoreCase(mode) ? "0" : "1");
        param.put("password", playerId);
        param.put("sid", generateSid(agent));
        param.put("lang", ctx.lang());
        param.put("gameType", stripProviderPrefix(gameCode));
        param.put("cur", ctx.currency());

        String encrypted = encryptDesBase64(buildAgParamString(param), encryptKey(ctx));
        String key = signBusinessParams(encrypted, md5Key(ctx));
        return ctx.requireApiGateway() + "/forwardGame.do?params=" + encodeUrl(encrypted) + "&key=" + encodeUrl(key);
    }

    @Override
    public List<ThirdGameCatalogItem> syncGames(TransferContext ctx) {
        if (isDryRun(ctx)) {
            return List.of(
                    buildCatalogItem("BAC", "AG Live Baccarat", "LIVE", ""),
                    buildCatalogItem("DT", "AG Dragon Tiger", "LIVE", ""),
                    buildCatalogItem("WH01", "AG Slot Classic", "SLOT", ""),
                    buildCatalogItem("HMPL", "AG Sky Hunter", "FISHING", "")
            );
        }
        // 旧版 AG 未提供目录拉取接口，需在后台配置
        return new ArrayList<>();
    }

    @Override
    public List<ThirdGameOrderItem> pullOrders(TransferContext ctx, LocalDateTime start, LocalDateTime end, String cursor) {
        if (isDryRun(ctx)) {
            return dryRunOrders(ctx, end);
        }
        int offsetHours = ctx.extInt("offsetHours", 0);
        LocalDateTime adjStart = start.plusHours(offsetHours).minusMinutes(2);
        LocalDateTime adjEnd = end.plusHours(offsetHours).minusMinutes(2);

        List<ThirdGameOrderItem> all = new ArrayList<>();
        // 合并旧版 AGStrategy（电子+捕鱼）与 AGVideoStrategy（真人视讯）三类拉单端点
        all.addAll(fetchOrders(ctx, adjStart, adjEnd, end, "/getslotorders_ex.xml", OrderChannel.SLOT));
        all.addAll(fetchOrders(ctx, adjStart, adjEnd, end, "/gethunterorders.xml", OrderChannel.FISHING));
        all.addAll(fetchOrders(ctx, adjStart, adjEnd, end, "/getorders.xml", OrderChannel.LIVE));
        return all;
    }

    private enum OrderChannel {
        SLOT, FISHING, LIVE
    }

    private List<ThirdGameOrderItem> fetchOrders(TransferContext ctx,
                                                 LocalDateTime start,
                                                 LocalDateTime end,
                                                 LocalDateTime fallbackTime,
                                                 String path,
                                                 OrderChannel channel) {
        String agent = cAgent(ctx);
        String md5 = md5Key(ctx);
        String baseUrl = StringUtils.hasText(ctx.recordUrl()) ? ctx.recordUrl() : ctx.requireApiGateway();
        String url = baseUrl + path;
        List<ThirdGameOrderItem> orders = new ArrayList<>();
        int page = 1;

        while (true) {
            Map<String, Object> param = new LinkedHashMap<>();
            param.put("cagent", agent);
            if (channel == OrderChannel.FISHING) {
                param.put("startdate", start.toEpochSecond(ZoneOffset.UTC));
                param.put("enddate", end.toEpochSecond(ZoneOffset.UTC));
            } else {
                param.put("startdate", start.format(AG_TIME_FMT));
                param.put("enddate", end.format(AG_TIME_FMT));
            }
            param.put("page", page);
            param.put("perpage", DEFAULT_PER_PAGE);
            String key = signOrderParams(param, md5);
            param.put("key", key);

            ThirdHttpResponse resp = httpClient.postForm(url, commonHeaders(agent), param, parseProxy(ctx));
            Document doc = parseXmlDocument(resp.body());
            if (doc == null) {
                break;
            }
            String info = readXmlAttrOrTag(doc, "result", "info");
            if (!"0".equals(info)) {
                break;
            }
            int totalPages = parseIntSafe(readXmlTag(doc, "totalpage"));
            if (totalPages <= 0) {
                break;
            }
            NodeList rows = doc.getElementsByTagName("row");
            for (int i = 0; i < rows.getLength(); i++) {
                Node node = rows.item(i);
                if (node.getNodeType() != Node.ELEMENT_NODE) {
                    continue;
                }
                ThirdGameOrderItem item = parseRow((Element) node, ctx, channel, fallbackTime);
                if (item != null) {
                    orders.add(item);
                }
            }
            if (page >= totalPages) {
                break;
            }
            page++;
        }
        return orders;
    }

    private ThirdGameOrderItem parseRow(Element row, TransferContext ctx, OrderChannel channel, LocalDateTime fallback) {
        String flag = attrOrChild(row, "flag");
        if (!"1".equals(flag)) {
            return null;
        }
        boolean isLive = channel == OrderChannel.LIVE;
        String playerName = attrOrChild(row, isLive ? "playName" : "username");
        Long userId = ctx.extractUserId(playerName);
        if (userId == null) {
            return null;
        }
        String billNo = attrOrChild(row, isLive ? "billNo" : "billno");
        if (!StringUtils.hasText(billNo)) {
            return null;
        }
        String rawGameCode = attrOrChild(row, isLive ? "gameType" : "gametype");
        String gameCode = isLive ? mapLiveGameCode(rawGameCode) : rawGameCode;
        String roundId = isLive ? attrOrChild(row, "gameCode") : billNo;

        BigDecimal bet = parseDecimalSafe(attrOrChild(row, isLive ? "betAmount" : "account")).abs();
        BigDecimal winLose = parseDecimalSafe(attrOrChild(row, isLive ? "netAmount" : "cus_account"));
        BigDecimal winAmount = bet.add(winLose).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);

        LocalDateTime betTime;
        LocalDateTime settleTime;
        if (channel == OrderChannel.FISHING) {
            betTime = parseEpochSeconds(attrOrChild(row, "billtime"), fallback);
            settleTime = parseEpochSeconds(attrOrChild(row, "reckontime"), fallback);
        } else if (isLive) {
            betTime = parseAgDateTime(attrOrChild(row, "betTime"), fallback);
            settleTime = parseAgDateTime(attrOrChild(row, "recalcuTime"), fallback);
        } else {
            betTime = parseAgDateTime(attrOrChild(row, "billtime"), fallback);
            settleTime = parseAgDateTime(attrOrChild(row, "reckontime"), fallback);
        }

        return ThirdGameOrderItem.builder()
                .roundOrderNo("AG_" + billNo)
                .externalRoundId(StringUtils.hasText(roundId) ? roundId : billNo)
                .externalTxId(billNo)
                .userId(userId)
                .gameCode(normalizeGameCode(gameCode))
                .betAmount(bet)
                .validBetAmount(bet)
                .winAmount(winAmount)
                .outcome(winAmount.compareTo(BigDecimal.ZERO) > 0 ? "WIN" : "LOSE")
                .currency(ctx.currency())
                .betTime(betTime)
                .settleTime(settleTime)
                .rawPayload(serializeElementAttrs(row))
                .build();
    }

    // ==================== 安全 XML 解析辅助（防 XXE） ====================

    private Document parseXmlDocument(String xml) {
        if (!StringUtils.hasText(xml)) {
            return null;
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        } catch (Exception ex) {
            log.warn("[AG] XML 解析失败: {}", ex.getMessage());
            return null;
        }
    }

    private String readXmlAttrOrTag(Document doc, String elementName, String key) {
        if (doc == null) {
            return null;
        }
        NodeList elems = doc.getElementsByTagName(elementName);
        if (elems.getLength() > 0 && elems.item(0) instanceof Element el) {
            String attr = el.getAttribute(key);
            if (StringUtils.hasText(attr)) {
                return attr.trim();
            }
        }
        return readXmlTag(doc, key);
    }

    private String readXmlTag(Document doc, String tagName) {
        NodeList nodes = doc.getElementsByTagName(tagName);
        if (nodes.getLength() == 0) {
            return null;
        }
        String text = nodes.item(0).getTextContent();
        return text == null ? null : text.trim();
    }

    private String attrOrChild(Element el, String name) {
        if (el.hasAttribute(name)) {
            return el.getAttribute(name).trim();
        }
        NodeList children = el.getElementsByTagName(name);
        if (children.getLength() > 0 && children.item(0).getTextContent() != null) {
            return children.item(0).getTextContent().trim();
        }
        return "";
    }

    private String serializeElementAttrs(Element el) {
        Map<String, String> map = new LinkedHashMap<>();
        NamedNodeMap attrs = el.getAttributes();
        for (int i = 0; i < attrs.getLength(); i++) {
            Node a = attrs.item(i);
            map.put(a.getNodeName(), a.getNodeValue());
        }
        return toJsonQuietly(map);
    }

    private BigDecimal parseDecimalSafe(String val) {
        if (!StringUtils.hasText(val)) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        try {
            return new BigDecimal(val.trim()).setScale(4, RoundingMode.HALF_UP);
        } catch (NumberFormatException ignored) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
    }

    private int parseIntSafe(String val) {
        if (!StringUtils.hasText(val)) {
            return 0;
        }
        try {
            return Integer.parseInt(val.trim());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private LocalDateTime parseEpochSeconds(String val, LocalDateTime fallback) {
        if (!StringUtils.hasText(val)) {
            return fallback;
        }
        try {
            long num = Long.parseLong(val.trim());
            long ms = num > 9_999_999_999L ? num : num * 1000L;
            return LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneOffset.UTC);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private LocalDateTime parseAgDateTime(String val, LocalDateTime fallback) {
        if (!StringUtils.hasText(val)) {
            return fallback;
        }
        try {
            return LocalDateTime.parse(val.trim(), AG_TIME_FMT);
        } catch (Exception ignored) {
            return fallback;
        }
    }
}
