package com.gamenext.finance.gateway;

import lombok.Builder;
import lombok.Value;

/**
 * 旧版三方支付商协议配置模板（不含任何密钥或商户号）。
 */
@Value
@Builder(toBuilder = true)
public class LegacyPaymentProfile {

    public enum ContentType {
        JSON,
        FORM
    }

    public enum SignMode {
        MD5_ASCII,
        MD5_ASCII_UPPER,
        MD5_CONCAT,
        HMAC_SHA256,
        RSA_SHA256
    }

    String profileCode;
    String displayName;
    String payInPath;
    String payOutPath;
    String queryPath;
    @Builder.Default
    ContentType contentType = ContentType.JSON;
    @Builder.Default
    SignMode signMode = SignMode.MD5_ASCII;
    /**
     * MD5_ASCII / MD5_ASCII_UPPER 模式下追加密钥的参数名（如 "key" 表示拼接 &key=secret；为空则直接拼接 secret）。
     */
    @Builder.Default
    String signKeyParam = "key";
    @Builder.Default
    String signField = "sign";
    @Builder.Default
    String notifySuccessResp = "success";
    @Builder.Default
    String merchantIdField = "merchantId";
    @Builder.Default
    String orderNoField = "orderNo";
    @Builder.Default
    String amountField = "amount";
    @Builder.Default
    String notifyUrlField = "notifyUrl";
}
