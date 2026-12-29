package com.gamenext.finance.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.finance.entity.FinanceGatewayNotifyLog;
import com.gamenext.finance.entity.FinancePayChannel;
import com.gamenext.finance.gateway.model.GatewayPayNotifyResult;
import com.gamenext.finance.gateway.model.GatewayPayRequest;
import com.gamenext.finance.gateway.model.GatewayPayResult;
import com.gamenext.finance.gateway.model.GatewayPayoutNotifyResult;
import com.gamenext.finance.gateway.model.GatewayPayoutRequest;
import com.gamenext.finance.gateway.model.GatewayPayoutResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 标准 HMAC-SHA256 支付/代付网关适配器（适用于通用三方聚合支付）。
 */
@Component
@RequiredArgsConstructor
public class StandardHmacPaymentGatewayAdapter implements PaymentGatewayAdapter {

    public static final String GATEWAY_CODE = "HMAC_STANDARD";

    private final ObjectMapper objectMapper;

    @Override
    public String getGatewayCode() {
        return GATEWAY_CODE;
    }

    @Override
    public GatewayPayResult createPayOrder(FinancePayChannel channel, GatewayPayRequest request) {
        Map<String, Object> config = GatewayCryptoUtils.parseJsonMap(channel.getGatewayConfigJson());
        String secret = GatewayCryptoUtils.extractSecret(config, "");
        if (!StringUtils.hasText(secret)) {
            return GatewayPayResult.builder()
                    .success(false)
                    .errorMsg("HMAC_STANDARD 通道未配置密钥")
                    .build();
        }
        long ts = Instant.now().getEpochSecond();
        String amountStr = request.getAmount().stripTrailingZeros().toPlainString();
        String canonical = channel.getMerchantId() + "|" + request.getOrderNo() + "|" + amountStr + "|" + ts;
        String sign = GatewayCryptoUtils.hmacSha256Hex(secret, canonical);

        String baseUrl = StringUtils.hasText(channel.getApiBaseUrl())
                ? channel.getApiBaseUrl().trim()
                : "https://gateway.gamenext.local/cashier";
        String sep = baseUrl.contains("?") ? "&" : "?";
        String payUrl = baseUrl + sep + "merchantId=" + channel.getMerchantId()
                + "&orderNo=" + request.getOrderNo()
                + "&amount=" + amountStr
                + "&ts=" + ts
                + "&sign=" + sign;

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("merchantId", channel.getMerchantId());
        payload.put("orderNo", request.getOrderNo());
        payload.put("amount", amountStr);
        payload.put("currency", request.getCurrency());
        payload.put("notifyUrl", request.getNotifyUrl());
        payload.put("timestamp", ts);
        payload.put("sign", sign);

        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            payloadJson = "{}";
        }

        return GatewayPayResult.builder()
                .success(true)
                .thirdPartyOrderNo("HMAC_PAY_" + request.getOrderNo())
                .payActionType("REDIRECT")
                .payUrl(payUrl)
                .payPayloadJson(payloadJson)
                .expireTime(LocalDateTime.now(ZoneOffset.UTC).plusMinutes(30))
                .build();
    }

    @Override
    public GatewayPayNotifyResult verifyAndParsePayNotify(FinancePayChannel channel,
                                                            Map<String, String> headers,
                                                            String rawBody) {
        Map<String, Object> config = GatewayCryptoUtils.parseJsonMap(channel.getGatewayConfigJson());
        String secret = GatewayCryptoUtils.extractSecret(config, "");
        if (!StringUtils.hasText(secret)) {
            return GatewayPayNotifyResult.builder()
                    .verified(false)
                    .verifyStatus(FinanceGatewayNotifyLog.VERIFY_FAIL)
                    .responseBody("missing_secret")
                    .errorMsg("通道未配置验签密钥")
                    .build();
        }
        Map<String, Object> body = GatewayCryptoUtils.parseJsonMap(rawBody);
        String orderNo = asString(body.get("orderNo"));
        String thirdPartyOrderNo = asString(body.get("thirdPartyOrderNo"));
        String notifyId = asString(body.get("notifyId"));
        String status = asString(body.get("status"));
        String timestamp = asString(body.get("timestamp"));
        String sign = firstNonBlank(headers.get("x-signature"), asString(body.get("sign")));
        BigDecimal paidAmount = parseDecimal(body.get("paidAmount"), body.get("amount"));

        if (!StringUtils.hasText(orderNo) || paidAmount == null) {
            return GatewayPayNotifyResult.builder()
                    .verified(false)
                    .verifyStatus(FinanceGatewayNotifyLog.VERIFY_FAIL)
                    .notifyId(notifyId)
                    .orderNo(orderNo)
                    .thirdPartyOrderNo(thirdPartyOrderNo)
                    .responseBody("fail")
                    .errorMsg("回调报文缺少 orderNo 或金额")
                    .build();
        }

        String canonical = orderNo + "|" + paidAmount.stripTrailingZeros().toPlainString() + "|" + status + "|" + timestamp;
        String expectedSign = GatewayCryptoUtils.hmacSha256Hex(secret, canonical);
        if (!GatewayCryptoUtils.constantTimeEquals(expectedSign, sign)) {
            return GatewayPayNotifyResult.builder()
                    .verified(false)
                    .verifyStatus(FinanceGatewayNotifyLog.VERIFY_FAIL)
                    .notifyId(notifyId)
                    .orderNo(orderNo)
                    .thirdPartyOrderNo(thirdPartyOrderNo)
                    .paidAmount(paidAmount)
                    .responseBody("invalid_sign")
                    .errorMsg("HMAC_STANDARD 签名校验失败")
                    .build();
        }

        boolean paidSuccess = "SUCCESS".equalsIgnoreCase(status) || "PAID".equalsIgnoreCase(status);
        return GatewayPayNotifyResult.builder()
                .verified(true)
                .verifyStatus(FinanceGatewayNotifyLog.VERIFY_PASS)
                .notifyId(StringUtils.hasText(notifyId) ? notifyId : "HMAC_" + orderNo)
                .orderNo(orderNo)
                .thirdPartyOrderNo(StringUtils.hasText(thirdPartyOrderNo) ? thirdPartyOrderNo : "HMAC_PAY_" + orderNo)
                .paidAmount(paidAmount)
                .paidSuccess(paidSuccess)
                .paidTime(LocalDateTime.now(ZoneOffset.UTC))
                .responseBody("success")
                .build();
    }

    @Override
    public GatewayPayoutResult submitPayout(FinancePayChannel channel, GatewayPayoutRequest request) {
        Map<String, Object> config = GatewayCryptoUtils.parseJsonMap(channel.getGatewayConfigJson());
        String secret = GatewayCryptoUtils.extractSecret(config, "");
        if (!StringUtils.hasText(secret)) {
            return GatewayPayoutResult.builder()
                    .accepted(false)
                    .syncFinalStatus(GatewayPayoutResult.STATUS_FAILED)
                    .errorMsg("HMAC_STANDARD 通道未配置密钥")
                    .build();
        }
        return GatewayPayoutResult.builder()
                .accepted(true)
                .syncFinalStatus(GatewayPayoutResult.STATUS_PROCESSING)
                .thirdPartyOrderNo("HMAC_WDR_" + request.getOrderNo())
                .build();
    }

    @Override
    public GatewayPayoutNotifyResult verifyAndParsePayoutNotify(FinancePayChannel channel,
                                                               Map<String, String> headers,
                                                               String rawBody) {
        Map<String, Object> config = GatewayCryptoUtils.parseJsonMap(channel.getGatewayConfigJson());
        String secret = GatewayCryptoUtils.extractSecret(config, "");
        if (!StringUtils.hasText(secret)) {
            return GatewayPayoutNotifyResult.builder()
                    .verified(false)
                    .verifyStatus(FinanceGatewayNotifyLog.VERIFY_FAIL)
                    .responseBody("missing_secret")
                    .errorMsg("通道未配置验签密钥")
                    .build();
        }
        Map<String, Object> body = GatewayCryptoUtils.parseJsonMap(rawBody);
        String orderNo = asString(body.get("orderNo"));
        String thirdPartyOrderNo = asString(body.get("thirdPartyOrderNo"));
        String notifyId = asString(body.get("notifyId"));
        String status = asString(body.get("status"));
        String timestamp = asString(body.get("timestamp"));
        String sign = firstNonBlank(headers.get("x-signature"), asString(body.get("sign")));

        if (!StringUtils.hasText(orderNo) || !StringUtils.hasText(status)) {
            return GatewayPayoutNotifyResult.builder()
                    .verified(false)
                    .verifyStatus(FinanceGatewayNotifyLog.VERIFY_FAIL)
                    .notifyId(notifyId)
                    .orderNo(orderNo)
                    .thirdPartyOrderNo(thirdPartyOrderNo)
                    .responseBody("fail")
                    .errorMsg("代付回调缺少 orderNo 或 status")
                    .build();
        }

        String canonical = orderNo + "|" + status + "|" + timestamp;
        String expectedSign = GatewayCryptoUtils.hmacSha256Hex(secret, canonical);
        if (!GatewayCryptoUtils.constantTimeEquals(expectedSign, sign)) {
            return GatewayPayoutNotifyResult.builder()
                    .verified(false)
                    .verifyStatus(FinanceGatewayNotifyLog.VERIFY_FAIL)
                    .notifyId(notifyId)
                    .orderNo(orderNo)
                    .thirdPartyOrderNo(thirdPartyOrderNo)
                    .responseBody("invalid_sign")
                    .errorMsg("HMAC_STANDARD 代付回调签名校验失败")
                    .build();
        }

        boolean payoutSuccess = "SUCCESS".equalsIgnoreCase(status) || "PAID".equalsIgnoreCase(status);
        return GatewayPayoutNotifyResult.builder()
                .verified(true)
                .verifyStatus(FinanceGatewayNotifyLog.VERIFY_PASS)
                .notifyId(StringUtils.hasText(notifyId) ? notifyId : "HMAC_WDR_" + orderNo)
                .orderNo(orderNo)
                .thirdPartyOrderNo(StringUtils.hasText(thirdPartyOrderNo) ? thirdPartyOrderNo : "HMAC_WDR_" + orderNo)
                .payoutSuccess(payoutSuccess)
                .paidTime(LocalDateTime.now(ZoneOffset.UTC))
                .responseBody("success")
                .errorMsg(payoutSuccess ? "" : asString(body.get("errorMsg")))
                .build();
    }

    private static String asString(Object val) {
        return val == null ? "" : val.toString().trim();
    }

    private static String firstNonBlank(String a, String b) {
        return StringUtils.hasText(a) ? a.trim() : (b == null ? "" : b.trim());
    }

    private static BigDecimal parseDecimal(Object primary, Object fallback) {
        Object val = primary != null ? primary : fallback;
        if (val == null || !StringUtils.hasText(val.toString())) {
            return null;
        }
        try {
            return new BigDecimal(val.toString().trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
