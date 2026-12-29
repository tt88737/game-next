package com.gamenext.finance.gateway;

import com.gamenext.finance.entity.FinanceGatewayNotifyLog;
import com.gamenext.finance.entity.FinancePayChannel;
import com.gamenext.finance.gateway.model.GatewayPayNotifyResult;
import com.gamenext.finance.gateway.model.GatewayPayRequest;
import com.gamenext.finance.gateway.model.GatewayPayResult;
import com.gamenext.finance.gateway.model.GatewayPayoutNotifyResult;
import com.gamenext.finance.gateway.model.GatewayPayoutRequest;
import com.gamenext.finance.gateway.model.GatewayPayoutResult;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;

/**
 * 沙箱/模拟支付网关适配器，用于联调、演示与自动化测试。
 */
@Component
public class MockPaymentGatewayAdapter implements PaymentGatewayAdapter {

    public static final String GATEWAY_CODE = "MOCK";
    private static final String DEFAULT_SECRET = "mock-gateway-secret";

    @Override
    public String getGatewayCode() {
        return GATEWAY_CODE;
    }

    @Override
    public GatewayPayResult createPayOrder(FinancePayChannel channel, GatewayPayRequest request) {
        String baseUrl = StringUtils.hasText(channel.getApiBaseUrl())
                ? channel.getApiBaseUrl().trim()
                : "https://mock-pay.gamenext.local/cashier";
        String sep = baseUrl.contains("?") ? "&" : "?";
        String payUrl = baseUrl + sep + "orderNo=" + request.getOrderNo()
                + "&amount=" + request.getAmount().stripTrailingZeros().toPlainString();

        return GatewayPayResult.builder()
                .success(true)
                .thirdPartyOrderNo("MOCK_PAY_" + request.getOrderNo())
                .payActionType("REDIRECT")
                .payUrl(payUrl)
                .payPayloadJson("{\"mode\":\"MOCK\",\"channelCode\":\"" + channel.getChannelCode() + "\"}")
                .expireTime(LocalDateTime.now(ZoneOffset.UTC).plusMinutes(30))
                .build();
    }

    @Override
    public GatewayPayNotifyResult verifyAndParsePayNotify(FinancePayChannel channel,
                                                            Map<String, String> headers,
                                                            String rawBody) {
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

        Map<String, Object> config = GatewayCryptoUtils.parseJsonMap(channel.getGatewayConfigJson());
        String secret = GatewayCryptoUtils.extractSecret(config, DEFAULT_SECRET);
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
                    .errorMsg("HMAC 签名校验失败")
                    .build();
        }

        boolean paidSuccess = "SUCCESS".equalsIgnoreCase(status) || "PAID".equalsIgnoreCase(status);
        return GatewayPayNotifyResult.builder()
                .verified(true)
                .verifyStatus(FinanceGatewayNotifyLog.VERIFY_PASS)
                .notifyId(StringUtils.hasText(notifyId) ? notifyId : "MOCK_" + orderNo)
                .orderNo(orderNo)
                .thirdPartyOrderNo(StringUtils.hasText(thirdPartyOrderNo) ? thirdPartyOrderNo : "MOCK_PAY_" + orderNo)
                .paidAmount(paidAmount)
                .paidSuccess(paidSuccess)
                .paidTime(LocalDateTime.now(ZoneOffset.UTC))
                .responseBody("success")
                .build();
    }

    @Override
    public GatewayPayoutResult submitPayout(FinancePayChannel channel, GatewayPayoutRequest request) {
        Map<String, Object> config = GatewayCryptoUtils.parseJsonMap(channel.getGatewayConfigJson());
        String mode = asString(config.get("mockPayoutMode"));
        String thirdNo = "MOCK_WDR_" + request.getOrderNo();

        if ("SYNC_FAIL".equalsIgnoreCase(mode)) {
            return GatewayPayoutResult.builder()
                    .accepted(false)
                    .syncFinalStatus(GatewayPayoutResult.STATUS_FAILED)
                    .thirdPartyOrderNo(thirdNo)
                    .errorMsg("模拟代付通道同步拒绝")
                    .build();
        }
        if ("SYNC_SUCCESS".equalsIgnoreCase(mode)) {
            return GatewayPayoutResult.builder()
                    .accepted(true)
                    .syncFinalStatus(GatewayPayoutResult.STATUS_SUCCESS)
                    .thirdPartyOrderNo(thirdNo)
                    .build();
        }
        return GatewayPayoutResult.builder()
                .accepted(true)
                .syncFinalStatus(GatewayPayoutResult.STATUS_PROCESSING)
                .thirdPartyOrderNo(thirdNo)
                .build();
    }

    @Override
    public GatewayPayoutNotifyResult verifyAndParsePayoutNotify(FinancePayChannel channel,
                                                               Map<String, String> headers,
                                                               String rawBody) {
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

        Map<String, Object> config = GatewayCryptoUtils.parseJsonMap(channel.getGatewayConfigJson());
        String secret = GatewayCryptoUtils.extractSecret(config, DEFAULT_SECRET);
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
                    .errorMsg("代付回调 HMAC 签名校验失败")
                    .build();
        }

        boolean payoutSuccess = "SUCCESS".equalsIgnoreCase(status) || "PAID".equalsIgnoreCase(status);
        return GatewayPayoutNotifyResult.builder()
                .verified(true)
                .verifyStatus(FinanceGatewayNotifyLog.VERIFY_PASS)
                .notifyId(StringUtils.hasText(notifyId) ? notifyId : "MOCK_WDR_" + orderNo)
                .orderNo(orderNo)
                .thirdPartyOrderNo(StringUtils.hasText(thirdPartyOrderNo) ? thirdPartyOrderNo : "MOCK_WDR_" + orderNo)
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
