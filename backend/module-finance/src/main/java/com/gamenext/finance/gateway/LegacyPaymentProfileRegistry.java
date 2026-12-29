package com.gamenext.finance.gateway;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static com.gamenext.finance.gateway.LegacyPaymentProfile.ContentType;
import static com.gamenext.finance.gateway.LegacyPaymentProfile.SignMode;

/**
 * 旧版 28 家三方支付商协议模板注册中心。
 * 仅保存公开的接口路径、报文格式与签名模式，严禁硬编码任何密钥或商户号。
 */
@Component
public class LegacyPaymentProfileRegistry {

    private final Map<String, LegacyPaymentProfile> profiles;

    public LegacyPaymentProfileRegistry() {
        Map<String, LegacyPaymentProfile> map = new LinkedHashMap<>();

        register(map, LegacyPaymentProfile.builder()
                .profileCode("AG_PAY").displayName("AG Pay")
                .payInPath("/api/payIn").payOutPath("/api/payOut")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("CECO_PAY").displayName("CeCo Pay")
                .payInPath("/api/pay/create_receivable_order").payOutPath("/api/pay/create_payment_order")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("CLOUDS_PAY").displayName("Clouds Pay")
                .payInPath("/api/payment/createOrder").payOutPath("/api/payout/createOrder").queryPath("/api/payment/findUtr")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("EASY_PAY").displayName("Easy Pay")
                .payInPath("/api/pay/create_receivable_order").payOutPath("/api/pay/create_payment_order")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("FINJA_PAY").displayName("Finja Pay")
                .payInPath("/api/orders/deposit").payOutPath("/api/orders/withdraw").queryPath("/api/orders/deposit/utrcode")
                .contentType(ContentType.JSON).signMode(SignMode.HMAC_SHA256)
                .signField("dataSignature")
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("GAAY_PAY").displayName("Gaay Pay")
                .payInPath("/api/payIn").payOutPath("/api/payOut")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("GLOBAL_PAY").displayName("Global Pay")
                .payInPath("/api/deposit/order").payOutPath("/api/payout/order")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("HAPPY_PAY").displayName("Happy Pay")
                .payInPath("/pay").payOutPath("/pay/repay")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("HK_PAY").displayName("HK Pay")
                .payInPath("/mcapi/prepaidorder/v2").payOutPath("/mcapi/prepaidpayorder")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("H_PAY").displayName("H Pay")
                .payInPath("/pay/center/deposit/apply").payOutPath("/pay/center/withdrawal/apply")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("HP_PAY").displayName("HP Pay")
                .payInPath("/pay").payOutPath("/pay/repay")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("INRU_PAY").displayName("Inru Pay")
                .payInPath("/api/open/merchant/trade/create").payOutPath("/api/open/merchant/payment/create")
                .contentType(ContentType.FORM).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("MAGIC_PAY").displayName("Magic Pay")
                .payInPath("/api/collection/create").payOutPath("/api/payment/create").queryPath("/api/collection/queryUtr")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("OS_PAY").displayName("OS Pay")
                .payInPath("/api/pay").payOutPath("/api/pay/df")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("OX_PAY").displayName("OX Pay")
                .payInPath("/mcapi/prepaidorder/v2").payOutPath("/mcapi/prepaidpayorder")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("RS_PAY").displayName("RS Pay")
                .payInPath("/apii/in/createOrder").payOutPath("/apii/out/createOrder").queryPath("/apii/in/utr/cha")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("RUPEE_LINK_PAY").displayName("RupeeLink Pay")
                .payInPath("/rupeeLink/api/pay").payOutPath("/rupeeLink/api/remit").queryPath("/rupeeLink/api/query/pay-order")
                .contentType(ContentType.FORM).signMode(SignMode.MD5_CONCAT)
                .orderNoField("orderCode")
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("SEVEN77_PAY").displayName("777 Pay")
                .payInPath("/open-api/create-pay-order").payOutPath("/open-api/create-payout-order").queryPath("/open-api/query-utr")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("SEVEN_DAY_PAY").displayName("7Day Pay")
                .payInPath("/pay").payOutPath("/pay/repay")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("SUPER_PAY").displayName("Super Pay")
                .payInPath("/api/payin/createOrder").payOutPath("/api/payout/createOrder").queryPath("/api/payin/queryUtr")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("TB_PAY").displayName("TB Pay")
                .payInPath("/pay/center/deposit/apply").payOutPath("/pay/center/withdrawal/apply")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("THREE_C_PAY").displayName("3C Pay")
                .payInPath("/api/order/create").payOutPath("/api/payorder/create").queryPath("/api/order/queryutr")
                .contentType(ContentType.JSON).signMode(SignMode.HMAC_SHA256)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("T_PAY").displayName("T Pay")
                .payInPath("/Pay_AddOrder").payOutPath("/Payment_Dfpay_add.html")
                .contentType(ContentType.FORM).signMode(SignMode.MD5_ASCII_UPPER)
                .signField("pay_md5sign").notifySuccessResp("OK")
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("TY_PAY").displayName("TY Pay")
                .payInPath("/api/order/create").payOutPath("/api/payorder/create").queryPath("/api/order/queryutr")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("U_PAY").displayName("U Pay")
                .payInPath("/payin/order").payOutPath("/payout/order")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_ASCII)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("UU_PAY").displayName("UU Pay")
                .payInPath("/uu-wallet/v1/apiCenter/deposit/apply").payOutPath("/uu-wallet/v1/apiCenter/withdrawal/apply")
                .contentType(ContentType.JSON).signMode(SignMode.RSA_SHA256)
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("VV_PAY").displayName("VV Pay")
                .payInPath("/api/payment/createOrder").payOutPath("/api/payout/createOrder").queryPath("/api/payment/queryUtr")
                .contentType(ContentType.JSON).signMode(SignMode.MD5_CONCAT)
                .orderNoField("orderId")
                .build());

        register(map, LegacyPaymentProfile.builder()
                .profileCode("YAYA_PAY").displayName("YaYa Pay")
                .payInPath("/gateway/order/create").payOutPath("/gateway/payout/create")
                .contentType(ContentType.JSON).signMode(SignMode.RSA_SHA256)
                .build());

        this.profiles = Collections.unmodifiableMap(map);
    }

    private static void register(Map<String, LegacyPaymentProfile> map, LegacyPaymentProfile profile) {
        map.put(profile.getProfileCode().toUpperCase(Locale.ROOT), profile);
    }

    public Optional<LegacyPaymentProfile> find(String code) {
        if (!StringUtils.hasText(code)) {
            return Optional.empty();
        }
        return Optional.ofNullable(profiles.get(code.trim().toUpperCase(Locale.ROOT)));
    }

    public boolean contains(String code) {
        return find(code).isPresent();
    }

    public List<LegacyPaymentProfile> listAll() {
        return List.copyOf(profiles.values());
    }
}
