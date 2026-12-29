package com.gamenext.finance.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.http.ProxySpec;
import com.gamenext.common.http.ThirdHttpClient;
import com.gamenext.common.http.ThirdHttpResponse;
import com.gamenext.finance.entity.FinanceGatewayNotifyLog;
import com.gamenext.finance.entity.FinancePayChannel;
import com.gamenext.finance.gateway.LegacyPaymentProfile.ContentType;
import com.gamenext.finance.gateway.LegacyPaymentProfile.SignMode;
import com.gamenext.finance.gateway.model.GatewayPayNotifyResult;
import com.gamenext.finance.gateway.model.GatewayPayRequest;
import com.gamenext.finance.gateway.model.GatewayPayResult;
import com.gamenext.finance.gateway.model.GatewayPayoutNotifyResult;
import com.gamenext.finance.gateway.model.GatewayPayoutRequest;
import com.gamenext.finance.gateway.model.GatewayPayoutResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 28 家旧版三方支付商统一可配置协议适配器。
 * 通过 profileCode 加载预置模板，并支持在 gatewayConfigJson 中覆盖任意路径、字段映射与签名模式。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ConfigurableLegacyPaymentGatewayAdapter implements PaymentGatewayAdapter {

    public static final String GATEWAY_CODE = "LEGACY_CONFIG";

    private static final Set<String> SUCCESS_STATUS_TOKENS = Set.of(
            "SUCCESS", "PAID", "SUCCEED", "COMPLETED", "TRADE_SUCCESS", "1", "2", "200", "00"
    );

    private final LegacyPaymentProfileRegistry profileRegistry;
    private final ThirdHttpClient thirdHttpClient;
    private final ObjectMapper objectMapper;

    @Override
    public String getGatewayCode() {
        return GATEWAY_CODE;
    }

    @Override
    public GatewayPayResult createPayOrder(FinancePayChannel channel, GatewayPayRequest request) {
        Map<String, Object> config = GatewayCryptoUtils.parseJsonMap(channel.getGatewayConfigJson());
        LegacyPaymentProfile profile = resolveProfile(channel, config);
        if (profile == null) {
            return GatewayPayResult.builder()
                    .success(false)
                    .errorMsg("未识别的旧版支付商 profileCode")
                    .build();
        }

        String credentialError = validateSignCredential(profile, config);
        if (credentialError != null) {
            return GatewayPayResult.builder()
                    .success(false)
                    .errorMsg(credentialError)
                    .build();
        }

        String amountStr = request.getAmount().stripTrailingZeros().toPlainString();
        Map<String, Object> params = new LinkedHashMap<>();
        if (StringUtils.hasText(channel.getMerchantId())) {
            params.put(profile.getMerchantIdField(), channel.getMerchantId().trim());
        }
        params.put(profile.getOrderNoField(), request.getOrderNo());
        params.put(profile.getAmountField(), amountStr);
        if (StringUtils.hasText(request.getCurrency())) {
            params.put("currency", request.getCurrency());
        }
        if (StringUtils.hasText(request.getNotifyUrl())) {
            params.put(profile.getNotifyUrlField(), request.getNotifyUrl());
        }
        if (StringUtils.hasText(request.getReturnUrl())) {
            params.put("returnUrl", request.getReturnUrl());
        }
        params.put("timestamp", String.valueOf(Instant.now().getEpochSecond()));

        // 允许通过 extraParams 透传三方特定字段（如 channelType / payType / productCode）
        Object extraObj = config.get("extraParams");
        if (extraObj instanceof Map<?, ?> extraMap) {
            for (Map.Entry<?, ?> entry : extraMap.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    params.put(entry.getKey().toString(), entry.getValue());
                }
            }
        }

        String sign = computeSign(profile, config, params);
        params.put(profile.getSignField(), sign);

        String requestUrl = buildFullUrl(channel.getApiBaseUrl(), profile.getPayInPath());

        if (isDryRun(channel, config)) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("profileCode", profile.getProfileCode());
            payload.put("signMode", profile.getSignMode().name());
            payload.put("contentType", profile.getContentType().name());
            payload.put("requestUrl", requestUrl);
            payload.put("params", params);
            payload.put("sign", sign);

            return GatewayPayResult.builder()
                    .success(true)
                    .thirdPartyOrderNo(profile.getProfileCode() + "_" + request.getOrderNo())
                    .payActionType("REDIRECT")
                    .payUrl(requestUrl + "?orderNo=" + request.getOrderNo() + "&sign=" + sign)
                    .payPayloadJson(toJson(payload))
                    .expireTime(LocalDateTime.now(ZoneOffset.UTC).plusMinutes(30))
                    .build();
        }

        ProxySpec proxySpec = parseProxy(config);
        Map<String, String> headers = parseHeaders(config);
        ThirdHttpResponse resp = profile.getContentType() == ContentType.FORM
                ? thirdHttpClient.postForm(requestUrl, headers, params, proxySpec)
                : thirdHttpClient.postJson(requestUrl, headers, params, proxySpec);

        if (resp.error() != null) {
            return GatewayPayResult.builder()
                    .success(false)
                    .errorMsg(profile.getProfileCode() + " 下单请求异常: " + resp.error())
                    .build();
        }
        if (!resp.is2xx() || !StringUtils.hasText(resp.body())) {
            return GatewayPayResult.builder()
                    .success(false)
                    .errorMsg(profile.getProfileCode() + " 下单失败 (HTTP " + resp.statusCode() + ")")
                    .build();
        }

        try {
            JsonNode root = objectMapper.readTree(resp.body());
            String payUrl = extractFirstText(root, "payUrl", "pay_url", "url", "cashierUrl", "paymentUrl", "h5Url");
            String thirdOrderNo = extractFirstText(root, "orderNo", "platformOrderNo", "platOrderNo", "tradeNo", "sysOrderNo", "orderId");
            if (!StringUtils.hasText(payUrl)) {
                String msg = extractFirstText(root, "msg", "message", "error", "errMsg");
                return GatewayPayResult.builder()
                        .success(false)
                        .errorMsg(StringUtils.hasText(msg) ? msg : profile.getProfileCode() + " 响应缺少 payUrl")
                        .build();
            }
            return GatewayPayResult.builder()
                    .success(true)
                    .thirdPartyOrderNo(StringUtils.hasText(thirdOrderNo) ? thirdOrderNo : profile.getProfileCode() + "_" + request.getOrderNo())
                    .payActionType("REDIRECT")
                    .payUrl(payUrl)
                    .payPayloadJson(resp.body())
                    .expireTime(LocalDateTime.now(ZoneOffset.UTC).plusMinutes(30))
                    .build();
        } catch (Exception ex) {
            log.warn("{} payIn response parse failed: {}", profile.getProfileCode(), ex.getMessage());
            return GatewayPayResult.builder()
                    .success(false)
                    .errorMsg(profile.getProfileCode() + " 响应解析失败: " + ex.getMessage())
                    .build();
        }
    }

    public GatewayPayoutResult createPayoutOrder(FinancePayChannel channel, GatewayPayoutRequest request) {
        return submitPayout(channel, request);
    }

    @Override
    public GatewayPayoutResult submitPayout(FinancePayChannel channel, GatewayPayoutRequest request) {
        Map<String, Object> config = GatewayCryptoUtils.parseJsonMap(channel.getGatewayConfigJson());
        LegacyPaymentProfile profile = resolveProfile(channel, config);
        if (profile == null) {
            return GatewayPayoutResult.builder()
                    .accepted(false)
                    .syncFinalStatus(GatewayPayoutResult.STATUS_FAILED)
                    .errorMsg("未识别的旧版支付商 profileCode")
                    .build();
        }

        String credentialError = validateSignCredential(profile, config);
        if (credentialError != null) {
            return GatewayPayoutResult.builder()
                    .accepted(false)
                    .syncFinalStatus(GatewayPayoutResult.STATUS_FAILED)
                    .errorMsg(credentialError)
                    .build();
        }

        String amountStr = request.getAmount().stripTrailingZeros().toPlainString();
        Map<String, Object> params = new LinkedHashMap<>();
        if (StringUtils.hasText(channel.getMerchantId())) {
            params.put(profile.getMerchantIdField(), channel.getMerchantId().trim());
        }
        params.put(profile.getOrderNoField(), request.getOrderNo());
        params.put(profile.getAmountField(), amountStr);
        if (StringUtils.hasText(request.getCurrency())) {
            params.put("currency", request.getCurrency());
        }
        if (StringUtils.hasText(request.getNotifyUrl())) {
            params.put(profile.getNotifyUrlField(), request.getNotifyUrl());
        }
        Map<String, Object> bankInfo = GatewayCryptoUtils.parseJsonMap(request.getBankSnapshotJson());
        for (Map.Entry<String, Object> entry : bankInfo.entrySet()) {
            if (entry.getValue() != null && StringUtils.hasText(entry.getValue().toString())) {
                params.putIfAbsent(entry.getKey(), entry.getValue().toString().trim());
            }
        }
        params.put("timestamp", String.valueOf(Instant.now().getEpochSecond()));

        String sign = computeSign(profile, config, params);
        params.put(profile.getSignField(), sign);

        String requestUrl = buildFullUrl(channel.getApiBaseUrl(), profile.getPayOutPath());
        if (isDryRun(channel, config)) {
            return GatewayPayoutResult.builder()
                    .accepted(true)
                    .syncFinalStatus(GatewayPayoutResult.STATUS_PROCESSING)
                    .thirdPartyOrderNo(profile.getProfileCode() + "_WDR_" + request.getOrderNo())
                    .build();
        }

        ProxySpec proxySpec = parseProxy(config);
        Map<String, String> headers = parseHeaders(config);
        ThirdHttpResponse resp = profile.getContentType() == ContentType.FORM
                ? thirdHttpClient.postForm(requestUrl, headers, params, proxySpec)
                : thirdHttpClient.postJson(requestUrl, headers, params, proxySpec);

        if (resp.error() != null) {
            return GatewayPayoutResult.builder()
                    .accepted(false)
                    .syncFinalStatus(GatewayPayoutResult.STATUS_FAILED)
                    .errorMsg(profile.getProfileCode() + " 代付请求异常: " + resp.error())
                    .build();
        }
        if (!resp.is2xx() || !StringUtils.hasText(resp.body())) {
            return GatewayPayoutResult.builder()
                    .accepted(false)
                    .syncFinalStatus(GatewayPayoutResult.STATUS_FAILED)
                    .errorMsg(profile.getProfileCode() + " 代付请求失败 (HTTP " + resp.statusCode() + ")")
                    .build();
        }

        try {
            JsonNode root = objectMapper.readTree(resp.body());
            String thirdOrderNo = extractFirstText(root, "orderNo", "platformOrderNo", "platOrderNo", "tradeNo", "sysOrderNo", "orderId");
            String code = extractFirstText(root, "code", "status", "retCode");
            if (StringUtils.hasText(code) && !Set.of("0", "200", "SUCCESS", "OK", "1", "TRUE").contains(code.toUpperCase(Locale.ROOT))) {
                String msg = extractFirstText(root, "msg", "message", "error", "errMsg");
                return GatewayPayoutResult.builder()
                        .accepted(false)
                        .syncFinalStatus(GatewayPayoutResult.STATUS_FAILED)
                        .errorMsg(StringUtils.hasText(msg) ? msg : profile.getProfileCode() + " 代付受理失败: code=" + code)
                        .build();
            }
            return GatewayPayoutResult.builder()
                    .accepted(true)
                    .syncFinalStatus(GatewayPayoutResult.STATUS_PROCESSING)
                    .thirdPartyOrderNo(StringUtils.hasText(thirdOrderNo) ? thirdOrderNo : profile.getProfileCode() + "_WDR_" + request.getOrderNo())
                    .build();
        } catch (Exception ex) {
            log.warn("{} payOut response parse failed: {}", profile.getProfileCode(), ex.getMessage());
            return GatewayPayoutResult.builder()
                    .accepted(false)
                    .syncFinalStatus(GatewayPayoutResult.STATUS_FAILED)
                    .errorMsg(profile.getProfileCode() + " 代付响应解析失败: " + ex.getMessage())
                    .build();
        }
    }

    public GatewayPayNotifyResult parseAndVerifyPayNotify(FinancePayChannel channel,
                                                          Map<String, String> headers,
                                                          String rawBody) {
        return verifyAndParsePayNotify(channel, headers, rawBody);
    }

    @Override
    public GatewayPayNotifyResult verifyAndParsePayNotify(FinancePayChannel channel,
                                                          Map<String, String> headers,
                                                          String rawBody) {
        Map<String, Object> config = GatewayCryptoUtils.parseJsonMap(channel.getGatewayConfigJson());
        LegacyPaymentProfile profile = resolveProfile(channel, config);
        if (profile == null) {
            return GatewayPayNotifyResult.builder()
                    .verified(false)
                    .verifyStatus(FinanceGatewayNotifyLog.VERIFY_FAIL)
                    .responseBody("unknown_profile")
                    .errorMsg("未识别的旧版支付商 profileCode")
                    .build();
        }

        Map<String, Object> body = parseNotifyPayload(rawBody);
        String orderNo = firstNonBlank(
                asString(body.get(profile.getOrderNoField())),
                asString(body.get("orderNo")),
                asString(body.get("order_no")),
                asString(body.get("mchOrderNo")),
                asString(body.get("merchantOrderNo")),
                asString(body.get("orderId")),
                asString(body.get("orderCode")),
                asString(body.get("out_trade_no"))
        );
        String thirdPartyOrderNo = firstNonBlank(
                asString(body.get("thirdPartyOrderNo")),
                asString(body.get("platformOrderNo")),
                asString(body.get("platOrderNo")),
                asString(body.get("tradeNo")),
                asString(body.get("sysOrderNo"))
        );
        String notifyId = asString(body.get("notifyId"));
        String status = firstNonBlank(
                asString(body.get("status")),
                asString(body.get("orderStatus")),
                asString(body.get("tradeStatus")),
                asString(body.get("state"))
        );
        BigDecimal paidAmount = parseDecimal(
                body.get("paidAmount"),
                body.get(profile.getAmountField()),
                body.get("amount"),
                body.get("payAmount"),
                body.get("actualAmount"),
                body.get("money")
        );

        if (!StringUtils.hasText(orderNo) || paidAmount == null) {
            return GatewayPayNotifyResult.builder()
                    .verified(false)
                    .verifyStatus(FinanceGatewayNotifyLog.VERIFY_FAIL)
                    .notifyId(notifyId)
                    .orderNo(orderNo)
                    .thirdPartyOrderNo(thirdPartyOrderNo)
                    .responseBody("fail")
                    .errorMsg("回调报文缺少订单号或金额")
                    .build();
        }

        String incomingSign = extractIncomingSign(profile, headers, body);
        if (!verifySign(profile, config, body, incomingSign)) {
            return GatewayPayNotifyResult.builder()
                    .verified(false)
                    .verifyStatus(FinanceGatewayNotifyLog.VERIFY_FAIL)
                    .notifyId(notifyId)
                    .orderNo(orderNo)
                    .thirdPartyOrderNo(thirdPartyOrderNo)
                    .paidAmount(paidAmount)
                    .responseBody("invalid_sign")
                    .errorMsg(profile.getProfileCode() + " 充值回调签名校验失败")
                    .build();
        }

        boolean paidSuccess = isSuccessStatus(status);
        return GatewayPayNotifyResult.builder()
                .verified(true)
                .verifyStatus(FinanceGatewayNotifyLog.VERIFY_PASS)
                .notifyId(StringUtils.hasText(notifyId) ? notifyId : profile.getProfileCode() + "_" + orderNo)
                .orderNo(orderNo)
                .thirdPartyOrderNo(StringUtils.hasText(thirdPartyOrderNo) ? thirdPartyOrderNo : profile.getProfileCode() + "_" + orderNo)
                .paidAmount(paidAmount)
                .paidSuccess(paidSuccess)
                .paidTime(LocalDateTime.now(ZoneOffset.UTC))
                .responseBody(profile.getNotifySuccessResp())
                .build();
    }

    public GatewayPayoutNotifyResult parseAndVerifyPayoutNotify(FinancePayChannel channel,
                                                                Map<String, String> headers,
                                                                String rawBody) {
        return verifyAndParsePayoutNotify(channel, headers, rawBody);
    }

    @Override
    public GatewayPayoutNotifyResult verifyAndParsePayoutNotify(FinancePayChannel channel,
                                                                Map<String, String> headers,
                                                                String rawBody) {
        Map<String, Object> config = GatewayCryptoUtils.parseJsonMap(channel.getGatewayConfigJson());
        LegacyPaymentProfile profile = resolveProfile(channel, config);
        if (profile == null) {
            return GatewayPayoutNotifyResult.builder()
                    .verified(false)
                    .verifyStatus(FinanceGatewayNotifyLog.VERIFY_FAIL)
                    .responseBody("unknown_profile")
                    .errorMsg("未识别的旧版支付商 profileCode")
                    .build();
        }

        Map<String, Object> body = parseNotifyPayload(rawBody);
        String orderNo = firstNonBlank(
                asString(body.get(profile.getOrderNoField())),
                asString(body.get("orderNo")),
                asString(body.get("order_no")),
                asString(body.get("mchOrderNo")),
                asString(body.get("merchantOrderNo")),
                asString(body.get("orderId")),
                asString(body.get("orderCode")),
                asString(body.get("out_trade_no"))
        );
        String thirdPartyOrderNo = firstNonBlank(
                asString(body.get("thirdPartyOrderNo")),
                asString(body.get("platformOrderNo")),
                asString(body.get("platOrderNo")),
                asString(body.get("tradeNo")),
                asString(body.get("sysOrderNo"))
        );
        String notifyId = asString(body.get("notifyId"));
        String status = firstNonBlank(
                asString(body.get("status")),
                asString(body.get("orderStatus")),
                asString(body.get("tradeStatus")),
                asString(body.get("state"))
        );

        if (!StringUtils.hasText(orderNo) || !StringUtils.hasText(status)) {
            return GatewayPayoutNotifyResult.builder()
                    .verified(false)
                    .verifyStatus(FinanceGatewayNotifyLog.VERIFY_FAIL)
                    .notifyId(notifyId)
                    .orderNo(orderNo)
                    .thirdPartyOrderNo(thirdPartyOrderNo)
                    .responseBody("fail")
                    .errorMsg("代付回调报文缺少订单号或状态")
                    .build();
        }

        String incomingSign = extractIncomingSign(profile, headers, body);
        if (!verifySign(profile, config, body, incomingSign)) {
            return GatewayPayoutNotifyResult.builder()
                    .verified(false)
                    .verifyStatus(FinanceGatewayNotifyLog.VERIFY_FAIL)
                    .notifyId(notifyId)
                    .orderNo(orderNo)
                    .thirdPartyOrderNo(thirdPartyOrderNo)
                    .responseBody("invalid_sign")
                    .errorMsg(profile.getProfileCode() + " 代付回调签名校验失败")
                    .build();
        }

        boolean payoutSuccess = isSuccessStatus(status);
        return GatewayPayoutNotifyResult.builder()
                .verified(true)
                .verifyStatus(FinanceGatewayNotifyLog.VERIFY_PASS)
                .notifyId(StringUtils.hasText(notifyId) ? notifyId : profile.getProfileCode() + "_WDR_" + orderNo)
                .orderNo(orderNo)
                .thirdPartyOrderNo(StringUtils.hasText(thirdPartyOrderNo) ? thirdPartyOrderNo : profile.getProfileCode() + "_WDR_" + orderNo)
                .payoutSuccess(payoutSuccess)
                .paidTime(LocalDateTime.now(ZoneOffset.UTC))
                .responseBody(profile.getNotifySuccessResp())
                .errorMsg(payoutSuccess ? "" : firstNonBlank(asString(body.get("errorMsg")), asString(body.get("msg"))))
                .build();
    }

    /**
     * 解析并合并 Profile（支持 gatewayConfigJson 中覆盖任意路径/字段映射）。
     */
    public LegacyPaymentProfile resolveProfile(FinancePayChannel channel, Map<String, Object> config) {
        String profileCode = firstNonBlank(asString(config.get("profileCode")), channel.getGatewayCode());
        LegacyPaymentProfile base = profileRegistry.find(profileCode).orElse(null);
        if (base == null) {
            return null;
        }
        LegacyPaymentProfile.LegacyPaymentProfileBuilder builder = base.toBuilder();
        if (StringUtils.hasText(asString(config.get("payInPath")))) {
            builder.payInPath(asString(config.get("payInPath")));
        }
        if (StringUtils.hasText(asString(config.get("payOutPath")))) {
            builder.payOutPath(asString(config.get("payOutPath")));
        }
        if (StringUtils.hasText(asString(config.get("queryPath")))) {
            builder.queryPath(asString(config.get("queryPath")));
        }
        if (StringUtils.hasText(asString(config.get("contentType")))) {
            try {
                builder.contentType(ContentType.valueOf(asString(config.get("contentType")).toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
                // 保持默认
            }
        }
        if (StringUtils.hasText(asString(config.get("signMode")))) {
            try {
                builder.signMode(SignMode.valueOf(asString(config.get("signMode")).toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
                // 保持默认
            }
        }
        if (config.containsKey("signKeyParam")) {
            builder.signKeyParam(asString(config.get("signKeyParam")));
        }
        if (StringUtils.hasText(asString(config.get("signField")))) {
            builder.signField(asString(config.get("signField")));
        }
        if (StringUtils.hasText(asString(config.get("notifySuccessResp")))) {
            builder.notifySuccessResp(asString(config.get("notifySuccessResp")));
        }
        if (StringUtils.hasText(asString(config.get("merchantIdField")))) {
            builder.merchantIdField(asString(config.get("merchantIdField")));
        }
        if (StringUtils.hasText(asString(config.get("orderNoField")))) {
            builder.orderNoField(asString(config.get("orderNoField")));
        }
        if (StringUtils.hasText(asString(config.get("amountField")))) {
            builder.amountField(asString(config.get("amountField")));
        }
        if (StringUtils.hasText(asString(config.get("notifyUrlField")))) {
            builder.notifyUrlField(asString(config.get("notifyUrlField")));
        }
        return builder.build();
    }

    public String computeSign(LegacyPaymentProfile profile, Map<String, Object> config, Map<String, Object> params) {
        List<String> exclude = List.of(profile.getSignField());
        String canonical = GatewayCryptoUtils.buildAsciiSignString(params, exclude);
        return switch (profile.getSignMode()) {
            case MD5_ASCII -> {
                String secret = GatewayCryptoUtils.extractSecret(config, "");
                String toSign = StringUtils.hasText(profile.getSignKeyParam())
                        ? canonical + "&" + profile.getSignKeyParam() + "=" + secret
                        : canonical + secret;
                yield GatewayCryptoUtils.md5Hex(toSign);
            }
            case MD5_ASCII_UPPER -> {
                String secret = GatewayCryptoUtils.extractSecret(config, "");
                String toSign = StringUtils.hasText(profile.getSignKeyParam())
                        ? canonical + "&" + profile.getSignKeyParam() + "=" + secret
                        : canonical + secret;
                yield GatewayCryptoUtils.md5Hex(toSign).toUpperCase(Locale.ROOT);
            }
            case MD5_CONCAT -> {
                String secret = GatewayCryptoUtils.extractSecret(config, "");
                String concatPayload = buildConcatPayload(config, params, canonical);
                yield GatewayCryptoUtils.md5Hex(concatPayload + secret);
            }
            case HMAC_SHA256 -> {
                String secret = GatewayCryptoUtils.extractSecret(config, "");
                yield GatewayCryptoUtils.hmacSha256Hex(secret, canonical);
            }
            case RSA_SHA256 -> {
                String privateKey = firstNonBlank(asString(config.get("privateKey")), asString(config.get("merchantPrivateKey")));
                yield GatewayCryptoUtils.rsaSha256Sign(canonical, privateKey);
            }
        };
    }

    public boolean verifySign(LegacyPaymentProfile profile, Map<String, Object> config,
                              Map<String, Object> body, String incomingSign) {
        if (!StringUtils.hasText(incomingSign)) {
            return false;
        }
        if (profile.getSignMode() == SignMode.RSA_SHA256) {
            String publicKey = firstNonBlank(asString(config.get("publicKey")), asString(config.get("platformPublicKey")));
            if (!StringUtils.hasText(publicKey)) {
                return false;
            }
            String canonical = GatewayCryptoUtils.buildAsciiSignString(body, List.of(profile.getSignField()));
            return GatewayCryptoUtils.rsaSha256Verify(canonical, incomingSign, publicKey);
        }
        String secret = GatewayCryptoUtils.extractSecret(config, "");
        if (!StringUtils.hasText(secret)) {
            return false;
        }
        String expected = computeSign(profile, config, body);
        return GatewayCryptoUtils.constantTimeEquals(expected, incomingSign);
    }

    private String validateSignCredential(LegacyPaymentProfile profile, Map<String, Object> config) {
        if (profile.getSignMode() == SignMode.RSA_SHA256) {
            String privateKey = firstNonBlank(asString(config.get("privateKey")), asString(config.get("merchantPrivateKey")));
            if (!StringUtils.hasText(privateKey)) {
                return profile.getProfileCode() + " 通道未配置 RSA privateKey";
            }
            return null;
        }
        String secret = GatewayCryptoUtils.extractSecret(config, "");
        if (!StringUtils.hasText(secret)) {
            return profile.getProfileCode() + " 通道未配置签名密钥 secret";
        }
        return null;
    }

    private String buildConcatPayload(Map<String, Object> config, Map<String, Object> params, String fallbackCanonical) {
        Object fieldsObj = config.get("concatFields");
        if (fieldsObj instanceof List<?> list && !list.isEmpty()) {
            String delimiter = asString(config.get("concatDelimiter"));
            StringBuilder sb = new StringBuilder();
            for (Object f : list) {
                if (f == null) {
                    continue;
                }
                Object v = params.get(f.toString());
                if (v != null) {
                    if (!sb.isEmpty() && StringUtils.hasText(delimiter)) {
                        sb.append(delimiter);
                    }
                    sb.append(v);
                }
            }
            if (!sb.isEmpty()) {
                return sb.toString();
            }
        }
        return fallbackCanonical;
    }

    private Map<String, Object> parseNotifyPayload(String rawBody) {
        if (!StringUtils.hasText(rawBody)) {
            return Collections.emptyMap();
        }
        String trimmed = rawBody.trim();
        if (trimmed.startsWith("{")) {
            return GatewayCryptoUtils.parseJsonMap(trimmed);
        }
        // 兼容 application/x-www-form-urlencoded 回调报文
        Map<String, Object> formMap = new LinkedHashMap<>();
        for (String pair : trimmed.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String k = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                String v = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                formMap.put(k, v);
            }
        }
        return formMap;
    }

    private String extractIncomingSign(LegacyPaymentProfile profile, Map<String, String> headers, Map<String, Object> body) {
        String bodySign = firstNonBlank(
                asString(body.get(profile.getSignField())),
                asString(body.get("sign")),
                asString(body.get("pay_md5sign")),
                asString(body.get("dataSignature"))
        );
        if (StringUtils.hasText(bodySign)) {
            return bodySign;
        }
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                if (e.getKey() != null && (e.getKey().equalsIgnoreCase("x-signature")
                        || e.getKey().equalsIgnoreCase("sign")
                        || e.getKey().equalsIgnoreCase(profile.getSignField()))) {
                    if (StringUtils.hasText(e.getValue())) {
                        return e.getValue().trim();
                    }
                }
            }
        }
        return "";
    }

    private static boolean isDryRun(FinancePayChannel channel, Map<String, Object> config) {
        Object dryRun = config.get("dryRun");
        if (dryRun instanceof Boolean b && b) {
            return true;
        }
        if (dryRun != null && "true".equalsIgnoreCase(dryRun.toString().trim())) {
            return true;
        }
        String baseUrl = channel.getApiBaseUrl();
        if (!StringUtils.hasText(baseUrl)) {
            return true;
        }
        String lower = baseUrl.toLowerCase(Locale.ROOT);
        return lower.contains(".local") || lower.contains("mock");
    }

    private static String buildFullUrl(String apiBaseUrl, String path) {
        String base = StringUtils.hasText(apiBaseUrl) ? apiBaseUrl.trim() : "https://legacy-gateway.gamenext.local";
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        String p = StringUtils.hasText(path) ? path.trim() : "";
        if (!p.startsWith("/")) {
            p = "/" + p;
        }
        return base + p;
    }

    private static ProxySpec parseProxy(Map<String, Object> config) {
        Object proxyObj = config.get("proxy");
        if (proxyObj instanceof Map<?, ?> m) {
            String host = asString(m.get("host"));
            int port = parseInt(m.get("port"), 0);
            if (StringUtils.hasText(host) && port > 0) {
                return new ProxySpec(host, port, asString(m.get("username")), asString(m.get("password")));
            }
        }
        String host = asString(config.get("proxyHost"));
        int port = parseInt(config.get("proxyPort"), 0);
        if (StringUtils.hasText(host) && port > 0) {
            return new ProxySpec(host, port, asString(config.get("proxyUsername")), asString(config.get("proxyPassword")));
        }
        return null;
    }

    private static Map<String, String> parseHeaders(Map<String, Object> config) {
        Object headersObj = config.get("headers");
        if (!(headersObj instanceof Map<?, ?> map)) {
            return Collections.emptyMap();
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                result.put(entry.getKey().toString(), entry.getValue().toString());
            }
        }
        return result;
    }

    private static String extractFirstText(JsonNode root, String... keys) {
        if (root == null || root.isMissingNode()) {
            return "";
        }
        for (String key : keys) {
            JsonNode direct = root.path(key);
            if (!direct.isMissingNode() && !direct.isNull() && StringUtils.hasText(direct.asText(""))) {
                return direct.asText("").trim();
            }
            JsonNode dataNode = root.path("data");
            if (dataNode.isObject()) {
                JsonNode nested = dataNode.path(key);
                if (!nested.isMissingNode() && !nested.isNull() && StringUtils.hasText(nested.asText(""))) {
                    return nested.asText("").trim();
                }
            }
        }
        return "";
    }

    private static boolean isSuccessStatus(String status) {
        return StringUtils.hasText(status) && SUCCESS_STATUS_TOKENS.contains(status.trim().toUpperCase(Locale.ROOT));
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private static String asString(Object val) {
        return val == null ? "" : val.toString().trim();
    }

    private static int parseInt(Object val, int defaultVal) {
        if (val == null) {
            return defaultVal;
        }
        try {
            return Integer.parseInt(val.toString().trim());
        } catch (NumberFormatException ex) {
            return defaultVal;
        }
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (StringUtils.hasText(v)) {
                return v.trim();
            }
        }
        return "";
    }

    private static BigDecimal parseDecimal(Object... candidates) {
        for (Object val : candidates) {
            if (val != null && StringUtils.hasText(val.toString())) {
                try {
                    return new BigDecimal(val.toString().trim());
                } catch (NumberFormatException ignored) {
                    // try next
                }
            }
        }
        return null;
    }
}
