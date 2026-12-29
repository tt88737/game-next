package com.gamenext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.NotifySendResult;
import com.gamenext.common.http.ThirdHttpClient;
import com.gamenext.common.http.ThirdHttpResponse;
import com.gamenext.finance.entity.FinancePayChannel;
import com.gamenext.finance.gateway.ConfigurableLegacyPaymentGatewayAdapter;
import com.gamenext.finance.gateway.GatewayCryptoUtils;
import com.gamenext.finance.gateway.LegacyPaymentProfile;
import com.gamenext.finance.gateway.LegacyPaymentProfileRegistry;
import com.gamenext.finance.gateway.PaymentGatewayAdapter;
import com.gamenext.finance.gateway.PaymentGatewayRouter;
import com.gamenext.finance.gateway.model.GatewayPayNotifyResult;
import com.gamenext.finance.gateway.model.GatewayPayRequest;
import com.gamenext.finance.gateway.model.GatewayPayResult;
import com.gamenext.finance.gateway.model.GatewayPayoutNotifyResult;
import com.gamenext.finance.gateway.model.GatewayPayoutRequest;
import com.gamenext.finance.gateway.model.GatewayPayoutResult;
import com.gamenext.system.entity.SysNotifyChannel;
import com.gamenext.system.notify.EmailNotifyChannelProvider;
import com.gamenext.system.notify.SmsNotifyChannelProvider;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec40NotifyAndLegacyPaymentIntegrationTest {

    private static final List<String> EXPECTED_28_PROFILES = List.of(
            "AG_PAY", "CECO_PAY", "CLOUDS_PAY", "EASY_PAY", "FINJA_PAY",
            "GAAY_PAY", "GLOBAL_PAY", "HAPPY_PAY", "HK_PAY", "H_PAY",
            "HP_PAY", "INRU_PAY", "MAGIC_PAY", "OS_PAY", "OX_PAY",
            "RS_PAY", "RUPEE_LINK_PAY", "SEVEN77_PAY", "SEVEN_DAY_PAY", "SUPER_PAY",
            "TB_PAY", "THREE_C_PAY", "T_PAY", "TY_PAY", "U_PAY",
            "UU_PAY", "VV_PAY", "YAYA_PAY"
    );

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private LegacyPaymentProfileRegistry profileRegistry;

    @Autowired
    private PaymentGatewayRouter gatewayRouter;

    @Autowired
    private ConfigurableLegacyPaymentGatewayAdapter legacyAdapter;

    @Autowired
    private SmsNotifyChannelProvider smsProvider;

    @Autowired
    private EmailNotifyChannelProvider emailProvider;

    @Autowired
    private ThirdHttpClient thirdHttpClient;

    @Test
    void shouldRegisterAll28LegacyProfilesAndRouteCorrectly() {
        List<LegacyPaymentProfile> all = profileRegistry.listAll();
        Assertions.assertEquals(28, all.size(), "必须精确注册 28 家旧版支付商 Profile");

        for (String code : EXPECTED_28_PROFILES) {
            Assertions.assertTrue(profileRegistry.contains(code), "缺少支付商 Profile: " + code);
            PaymentGatewayAdapter adapter = gatewayRouter.getRequiredAdapter(code);
            Assertions.assertSame(legacyAdapter, adapter, code + " 应路由至 ConfigurableLegacyPaymentGatewayAdapter");
        }
        Assertions.assertSame(legacyAdapter, gatewayRouter.getRequiredAdapter("LEGACY_CONFIG"));

        // 核对关键路径与签名模式对齐旧版
        LegacyPaymentProfile agPay = profileRegistry.find("AG_PAY").orElseThrow();
        Assertions.assertEquals("/api/payIn", agPay.getPayInPath());
        Assertions.assertEquals("/api/payOut", agPay.getPayOutPath());

        LegacyPaymentProfile gaayPay = profileRegistry.find("GAAY_PAY").orElseThrow();
        Assertions.assertEquals("/api/payIn", gaayPay.getPayInPath());
        Assertions.assertEquals("/api/payOut", gaayPay.getPayOutPath());

        LegacyPaymentProfile cecoPay = profileRegistry.find("CECO_PAY").orElseThrow();
        Assertions.assertEquals("/api/pay/create_receivable_order", cecoPay.getPayInPath());

        LegacyPaymentProfile easyPay = profileRegistry.find("EASY_PAY").orElseThrow();
        Assertions.assertEquals("/api/pay/create_receivable_order", easyPay.getPayInPath());

        LegacyPaymentProfile superPay = profileRegistry.find("SUPER_PAY").orElseThrow();
        Assertions.assertEquals("/api/payin/createOrder", superPay.getPayInPath());
        Assertions.assertEquals(LegacyPaymentProfile.SignMode.MD5_ASCII, superPay.getSignMode());

        LegacyPaymentProfile uuPay = profileRegistry.find("UU_PAY").orElseThrow();
        Assertions.assertEquals("/uu-wallet/v1/apiCenter/deposit/apply", uuPay.getPayInPath());
        Assertions.assertEquals(LegacyPaymentProfile.SignMode.RSA_SHA256, uuPay.getSignMode());
    }

    @Test
    void shouldSupportMd5PayOrderAndNotifyVerifyForSuperPayAndAgPay() throws Exception {
        String testSecret = "unit_test_md5_secret_super";

        FinancePayChannel superChannel = new FinancePayChannel();
        superChannel.setGatewayCode("LEGACY_CONFIG");
        superChannel.setMerchantId("TEST_MCH_SUPER");
        superChannel.setApiBaseUrl("https://superpay.test.local");
        superChannel.setGatewayConfigJson(objectMapper.writeValueAsString(Map.of(
                "profileCode", "SUPER_PAY",
                "secret", testSecret,
                "dryRun", true
        )));

        GatewayPayRequest payReq = GatewayPayRequest.builder()
                .orderNo("ORD_SUPER_1001")
                .amount(new BigDecimal("100.50"))
                .currency("INR")
                .notifyUrl("https://api.test.local/notify/super")
                .build();

        GatewayPayResult payResult = legacyAdapter.createPayOrder(superChannel, payReq);
        Assertions.assertTrue(payResult.isSuccess());
        Assertions.assertTrue(payResult.getPayUrl().contains("/api/payin/createOrder"));
        JsonNode payload = objectMapper.readTree(payResult.getPayPayloadJson());
        Assertions.assertEquals("SUPER_PAY", payload.path("profileCode").asText());
        Assertions.assertTrue(payload.path("sign").asText().length() == 32);

        // 构造合法 MD5 充值回调并验签
        Map<String, Object> notifyBody = new LinkedHashMap<>();
        notifyBody.put("orderNo", "ORD_SUPER_1001");
        notifyBody.put("thirdPartyOrderNo", "TP_SUPER_999");
        notifyBody.put("amount", "100.50");
        notifyBody.put("status", "SUCCESS");
        String canonical = GatewayCryptoUtils.buildAsciiSignString(notifyBody, List.of("sign"));
        String validSign = GatewayCryptoUtils.md5Hex(canonical + "&key=" + testSecret);
        notifyBody.put("sign", validSign);

        GatewayPayNotifyResult passNotify = legacyAdapter.parseAndVerifyPayNotify(
                superChannel, Collections.emptyMap(), objectMapper.writeValueAsString(notifyBody));
        Assertions.assertTrue(passNotify.isVerified());
        Assertions.assertTrue(passNotify.isPaidSuccess());
        Assertions.assertEquals("ORD_SUPER_1001", passNotify.getOrderNo());
        Assertions.assertEquals(0, new BigDecimal("100.50").compareTo(passNotify.getPaidAmount()));
        Assertions.assertEquals("success", passNotify.getResponseBody());

        // 篡改签名必须失败
        notifyBody.put("sign", "00000000000000000000000000000000");
        GatewayPayNotifyResult failNotify = legacyAdapter.parseAndVerifyPayNotify(
                superChannel, Collections.emptyMap(), objectMapper.writeValueAsString(notifyBody));
        Assertions.assertFalse(failNotify.isVerified());

        // AG_PAY 代付下单 + 回调验签 + 路径覆盖验证
        FinancePayChannel agChannel = new FinancePayChannel();
        agChannel.setGatewayCode("AG_PAY");
        agChannel.setMerchantId("TEST_MCH_AG");
        agChannel.setApiBaseUrl("https://agpay.test.local");
        agChannel.setGatewayConfigJson(objectMapper.writeValueAsString(Map.of(
                "secret", "unit_test_md5_secret_ag",
                "dryRun", true
        )));

        GatewayPayoutResult payoutRes = legacyAdapter.createPayoutOrder(agChannel, GatewayPayoutRequest.builder()
                .orderNo("WDR_AG_2001")
                .amount(new BigDecimal("250.00"))
                .currency("INR")
                .bankSnapshotJson("{\"accountNo\":\"622200001111\"}")
                .notifyUrl("https://api.test.local/notify/ag")
                .build());
        Assertions.assertTrue(payoutRes.isAccepted());
        Assertions.assertEquals(GatewayPayoutResult.STATUS_PROCESSING, payoutRes.getSyncFinalStatus());

        Map<String, Object> payoutNotify = new LinkedHashMap<>();
        payoutNotify.put("orderNo", "WDR_AG_2001");
        payoutNotify.put("status", "PAID");
        String agCanonical = GatewayCryptoUtils.buildAsciiSignString(payoutNotify, List.of("sign"));
        payoutNotify.put("sign", GatewayCryptoUtils.md5Hex(agCanonical + "&key=unit_test_md5_secret_ag"));

        GatewayPayoutNotifyResult payoutNotifyRes = legacyAdapter.parseAndVerifyPayoutNotify(
                agChannel, Collections.emptyMap(), objectMapper.writeValueAsString(payoutNotify));
        Assertions.assertTrue(payoutNotifyRes.isVerified());
        Assertions.assertTrue(payoutNotifyRes.isPayoutSuccess());
        Assertions.assertEquals("WDR_AG_2001", payoutNotifyRes.getOrderNo());
    }

    @Test
    void shouldSupportRsaSignAndNotifyVerifyForUuPayAndYaYaPay() throws Exception {
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA");
        keyGen.initialize(2048);
        KeyPair kp = keyGen.generateKeyPair();
        String privateKeyB64 = Base64.getEncoder().encodeToString(kp.getPrivate().getEncoded());
        String publicKeyB64 = Base64.getEncoder().encodeToString(kp.getPublic().getEncoded());

        for (String profileCode : List.of("UU_PAY", "YAYA_PAY")) {
            FinancePayChannel channel = new FinancePayChannel();
            channel.setGatewayCode(profileCode);
            channel.setMerchantId("TEST_MCH_" + profileCode);
            channel.setApiBaseUrl("https://rsa.test.local");
            channel.setGatewayConfigJson(objectMapper.writeValueAsString(Map.of(
                    "privateKey", privateKeyB64,
                    "publicKey", publicKeyB64,
                    "dryRun", true
            )));

            GatewayPayResult payResult = legacyAdapter.createPayOrder(channel, GatewayPayRequest.builder()
                    .orderNo("ORD_" + profileCode + "_01")
                    .amount(new BigDecimal("500.00"))
                    .currency("INR")
                    .notifyUrl("https://api.test.local/notify/" + profileCode)
                    .build());
            Assertions.assertTrue(payResult.isSuccess(), profileCode + " RSA 下单应成功");

            JsonNode payload = objectMapper.readTree(payResult.getPayPayloadJson());
            String generatedSign = payload.path("sign").asText();
            @SuppressWarnings("unchecked")
            Map<String, Object> signedParams = objectMapper.convertValue(payload.path("params"), Map.class);
            String canonicalReq = GatewayCryptoUtils.buildAsciiSignString(signedParams, List.of("sign"));
            Assertions.assertTrue(GatewayCryptoUtils.rsaSha256Verify(canonicalReq, generatedSign, publicKeyB64),
                    profileCode + " 下单 RSA 签名应可通过公钥验真");

            // 模拟三方回调 RSA 验签
            Map<String, Object> notifyBody = new LinkedHashMap<>();
            notifyBody.put("orderNo", "ORD_" + profileCode + "_01");
            notifyBody.put("amount", "500.00");
            notifyBody.put("status", "SUCCESS");
            String canonicalNotify = GatewayCryptoUtils.buildAsciiSignString(notifyBody, List.of("sign"));
            notifyBody.put("sign", GatewayCryptoUtils.rsaSha256Sign(canonicalNotify, privateKeyB64));

            GatewayPayNotifyResult ok = legacyAdapter.parseAndVerifyPayNotify(
                    channel, Collections.emptyMap(), objectMapper.writeValueAsString(notifyBody));
            Assertions.assertTrue(ok.isVerified(), profileCode + " RSA 回调验签应通过");
            Assertions.assertTrue(ok.isPaidSuccess());

            // 篡改金额后验签应失败
            notifyBody.put("amount", "999.00");
            GatewayPayNotifyResult tampered = legacyAdapter.parseAndVerifyPayNotify(
                    channel, Collections.emptyMap(), objectMapper.writeValueAsString(notifyBody));
            Assertions.assertFalse(tampered.isVerified(), profileCode + " 篡改报文后 RSA 验签必须失败");
        }
    }

    @Test
    void shouldValidateBuKaSmsSignatureAndConfigAndAliyunDmEmail() throws Exception {
        // 1. 验证 BuKaSms 签名算法与旧版一致：md5Hex(apiKey + apiSecret + ts).toLowerCase()
        String apiKey = "bk_key_demo";
        String apiSecret = "bk_secret_demo";
        long ts = 1700000000L;
        String expected = GatewayCryptoUtils.md5Hex(apiKey + apiSecret + ts);
        Assertions.assertEquals(expected, SmsNotifyChannelProvider.computeBuKaSign(apiKey, apiSecret, ts));

        // 2. 配置缺失校验
        SysNotifyChannel smsChannel = new SysNotifyChannel();
        smsChannel.setChannelType("SMS");
        JsonNode incompleteBuka = objectMapper.readTree("{\"provider\":\"buka\",\"apiKey\":\"only_key\"}");
        NotifySendResult failRes = smsProvider.send(smsChannel, incompleteBuka, "919876543210", "OTP 123456");
        Assertions.assertFalse(failRes.isSuccess());
        Assertions.assertTrue(failRes.getErrorMsg().contains("apiKey/apiSecret/appId"));

        // 3. BuKa dryRun 完整流程通过
        JsonNode validBuka = objectMapper.readTree(
                "{\"provider\":\"buka\",\"apiKey\":\"bk_key\",\"apiSecret\":\"bk_sec\",\"appId\":\"app_01\",\"dryRun\":true}");
        NotifySendResult okRes = smsProvider.send(smsChannel, validBuka, "919876543210", "OTP 123456");
        Assertions.assertTrue(okRes.isSuccess());
        Assertions.assertTrue(okRes.getProviderMsgId().startsWith("BK"));

        // 4. 阿里云 DirectMail 配置缺失校验 & dryRun 通过
        SysNotifyChannel emailChannel = new SysNotifyChannel();
        emailChannel.setChannelType("EMAIL");
        JsonNode incompleteDm = objectMapper.readTree("{\"provider\":\"aliyun_dm\",\"accessKeyId\":\"ak\"}");
        NotifySendResult dmFail = emailProvider.send(emailChannel, incompleteDm, "test@example.com", "Hello");
        Assertions.assertFalse(dmFail.isSuccess());
        Assertions.assertTrue(dmFail.getErrorMsg().contains("accessKeyId/accessKeySecret/accountName"));

        JsonNode validDm = objectMapper.readTree(
                "{\"provider\":\"aliyun_dm\",\"accessKeyId\":\"ak\",\"accessKeySecret\":\"sk\",\"accountName\":\"noreply@demo.com\",\"dryRun\":true}");
        NotifySendResult dmOk = emailProvider.send(emailChannel, validDm, "test@example.com", "<b>Hello</b>");
        Assertions.assertTrue(dmOk.isSuccess());

        // 5. ThirdHttpClient 异常收口不抛未捕获异常
        ThirdHttpResponse errResp = thirdHttpClient.get("http://127.0.0.1:1/unreachable", null, null);
        Assertions.assertFalse(errResp.is2xx());
        Assertions.assertNotNull(errResp.error());
    }

    @Test
    void shouldReturn28PaymentProfilesFromAdminEndpoint() throws Exception {
        String adminToken = loginAdmin("admin", "Admin@123");

        MvcResult res = mockMvc.perform(get("/api/v1/admin/finance/payment-profiles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(28))
                .andReturn();

        JsonNode data = objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
        Assertions.assertEquals(28, data.size());
    }

    private String loginAdmin(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data")
                .path("token")
                .asText();
    }
}
