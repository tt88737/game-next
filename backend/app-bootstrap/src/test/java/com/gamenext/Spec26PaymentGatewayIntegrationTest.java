package com.gamenext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.finance.gateway.GatewayCryptoUtils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec26PaymentGatewayIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldSupportGatewayRechargeCallbackAndPayoutStateMachine() throws Exception {
        String adminToken = loginAdmin("admin", "Admin@123");
        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);
        String mockCode = "MOCK_GW_" + suffix;
        String hmacCode = "HMAC_GW_" + suffix;
        String mockSecret = "sec_mock_987654";
        String hmacSecret = "sec_hmac_123456";

        Long mockChannelId = null;
        Long hmacChannelId = null;

        try {
            // 1. 创建 MOCK 双向通道 & HMAC_STANDARD 充值通道，验证密钥脱敏与保留
            MvcResult c1 = mockMvc.perform(post("/api/v1/admin/finance/channels")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.ofEntries(
                                    Map.entry("channelCode", mockCode),
                                    Map.entry("channelName", "模拟网关通道"),
                                    Map.entry("channelType", "FAST"),
                                    Map.entry("bizScene", "BOTH"),
                                    Map.entry("gatewayCode", "MOCK"),
                                    Map.entry("currency", "CNY"),
                                    Map.entry("merchantId", "MCH_MOCK_01"),
                                    Map.entry("apiBaseUrl", "https://mock.local/pay"),
                                    Map.entry("gatewayConfigJson", "{\"secret\":\"" + mockSecret + "\"}"),
                                    Map.entry("notifyUrl", "https://api.local/api/v1/public/finance/notify/" + mockCode),
                                    Map.entry("ipWhitelist", "127.0.0.1"),
                                    Map.entry("minAmount", "10.00"),
                                    Map.entry("maxAmount", "50000.00"),
                                    Map.entry("bonusRate", "0.0500"),
                                    Map.entry("feeRate", "0.0100"),
                                    Map.entry("sortOrder", 10),
                                    Map.entry("status", 1),
                                    Map.entry("remark", "Spec26 MOCK")
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            mockChannelId = readData(c1).asLong();

            MvcResult c2 = mockMvc.perform(post("/api/v1/admin/finance/channels")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.ofEntries(
                                    Map.entry("channelCode", hmacCode),
                                    Map.entry("channelName", "HMAC标准通道"),
                                    Map.entry("channelType", "FAST"),
                                    Map.entry("bizScene", "RECHARGE"),
                                    Map.entry("gatewayCode", "HMAC_STANDARD"),
                                    Map.entry("merchantId", "MCH_HMAC_01"),
                                    Map.entry("gatewayConfigJson", "{\"apiSecret\":\"" + hmacSecret + "\"}"),
                                    Map.entry("minAmount", "10.00"),
                                    Map.entry("maxAmount", "50000.00"),
                                    Map.entry("bonusRate", "0.0000"),
                                    Map.entry("sortOrder", 11),
                                    Map.entry("status", 1)
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            hmacChannelId = readData(c2).asLong();

            // Admin 列表返回脱敏密钥
            MvcResult adminChannels = mockMvc.perform(get("/api/v1/admin/finance/channels")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            String adminChannelsJson = readData(adminChannels).toString();
            Assertions.assertFalse(adminChannelsJson.contains(mockSecret));
            Assertions.assertFalse(adminChannelsJson.contains(hmacSecret));
            Assertions.assertTrue(adminChannelsJson.contains("****"));

            // 2. 注册 H5 会员并校验 H5 通道列表不泄露配置
            JsonNode member = registerH5("s26_u_" + suffix, "127.0.0.1");
            long userId = member.get("userId").asLong();
            String h5Token = member.get("token").asText();

            MvcResult h5Channels = mockMvc.perform(get("/api/v1/h5/finance/channels")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            String h5ChannelsJson = readData(h5Channels).toString();
            Assertions.assertFalse(h5ChannelsJson.contains(mockSecret));
            Assertions.assertTrue(h5ChannelsJson.contains(mockCode));

            // 3. H5 发起三方充值下单 -> 返回 payUrl & payActionType=REDIRECT
            MvcResult rcgRes = mockMvc.perform(post("/api/v1/h5/finance/recharge")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "amount", new BigDecimal("200.00"),
                                    "channelCode", mockCode
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.payActionType").value("REDIRECT"))
                    .andReturn();
            JsonNode rcgData = readData(rcgRes);
            String rcgOrderNo = rcgData.get("orderNo").asText();
            Assertions.assertTrue(rcgData.get("payUrl").asText().contains(rcgOrderNo));

            // 4. 错误签名回调 -> 拒绝入账
            String ts = "1766650000";
            mockMvc.perform(post("/api/v1/public/finance/notify/" + mockCode)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "notifyId", "NTF_BAD_" + suffix,
                                    "orderNo", rcgOrderNo,
                                    "paidAmount", "200",
                                    "status", "SUCCESS",
                                    "timestamp", ts,
                                    "sign", "bad_signature"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(result -> Assertions.assertEquals("invalid_sign", result.getResponse().getContentAsString()));

            // 5. 金额不符回调 -> 拒绝入账
            String mismatchSign = GatewayCryptoUtils.hmacSha256Hex(mockSecret, rcgOrderNo + "|100|SUCCESS|" + ts);
            mockMvc.perform(post("/api/v1/public/finance/notify/" + mockCode)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "notifyId", "NTF_MISMATCH_" + suffix,
                                    "orderNo", rcgOrderNo,
                                    "paidAmount", "100",
                                    "status", "SUCCESS",
                                    "timestamp", ts,
                                    "sign", mismatchSign
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(result -> Assertions.assertEquals("amount_mismatch", result.getResponse().getContentAsString()));

            // 6. 合法签名回调 -> 幂等入账（200.00 本金 + 10.00 赠送 = 210.00）
            String validSign = GatewayCryptoUtils.hmacSha256Hex(mockSecret, rcgOrderNo + "|200|SUCCESS|" + ts);
            String notifyBody = objectMapper.writeValueAsString(Map.of(
                    "notifyId", "NTF_OK_" + suffix,
                    "orderNo", rcgOrderNo,
                    "thirdPartyOrderNo", "TP_RCG_" + suffix,
                    "paidAmount", "200",
                    "status", "SUCCESS",
                    "timestamp", ts,
                    "sign", validSign
            ));
            mockMvc.perform(post("/api/v1/public/finance/notify/" + mockCode)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(notifyBody))
                    .andExpect(status().isOk())
                    .andExpect(result -> Assertions.assertEquals("success", result.getResponse().getContentAsString()));

            // 重复回调 -> 仍返回 success 但不重复加款
            mockMvc.perform(post("/api/v1/public/finance/notify/" + mockCode)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(notifyBody))
                    .andExpect(status().isOk())
                    .andExpect(result -> Assertions.assertEquals("success", result.getResponse().getContentAsString()));

            BigDecimal balanceAfterRcg = jdbcTemplate.queryForObject(
                    "SELECT balance FROM finance_wallet WHERE user_id = ?", BigDecimal.class, userId);
            Assertions.assertEquals(0, new BigDecimal("210.0000").compareTo(balanceAfterRcg));

            // 清零打码量以便发起提现
            mockMvc.perform(post("/api/v1/admin/finance/turnover/adjust")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "userId", userId,
                                    "mode", "CLEAR",
                                    "amount", BigDecimal.ZERO,
                                    "remark", "Spec26清零打码"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            // 绑卡
            MvcResult bankRes = mockMvc.perform(post("/api/v1/h5/finance/bank-cards")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "accountType", "BANK",
                                    "bankName", "工商银行",
                                    "accountName", "网关测试员",
                                    "cardNo", "62220202" + suffix
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            long bankCardId = readData(bankRes).asLong();

            // 7. 发起提现单1（100.00） -> 审核通过进入 STATUS_PAYING(3) -> 代付成功回调转 STATUS_PAID(4)
            MvcResult w1Res = mockMvc.perform(post("/api/v1/h5/finance/withdraw")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "bankCardId", bankCardId,
                                    "amount", new BigDecimal("100.00")
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            long w1Id = readData(w1Res).get("id").asLong();
            String w1OrderNo = readData(w1Res).get("orderNo").asText();

            mockMvc.perform(post("/api/v1/admin/finance/withdraw/" + w1Id + "/approve")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "channelCode", mockCode,
                                    "remark", "走MOCK代付"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            Integer w1StatusPaying = jdbcTemplate.queryForObject(
                    "SELECT status FROM finance_withdraw_order WHERE id = ?", Integer.class, w1Id);
            Assertions.assertEquals(3, w1StatusPaying);

            String payoutOkSign = GatewayCryptoUtils.hmacSha256Hex(mockSecret, w1OrderNo + "|SUCCESS|" + ts);
            mockMvc.perform(post("/api/v1/public/finance/notify/" + mockCode)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "bizType", "WITHDRAW",
                                    "notifyId", "NTF_WDR_OK_" + suffix,
                                    "orderNo", w1OrderNo,
                                    "thirdPartyOrderNo", "TP_WDR_" + suffix,
                                    "status", "SUCCESS",
                                    "timestamp", ts,
                                    "sign", payoutOkSign
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(result -> Assertions.assertEquals("success", result.getResponse().getContentAsString()));

            Integer w1StatusPaid = jdbcTemplate.queryForObject(
                    "SELECT status FROM finance_withdraw_order WHERE id = ?", Integer.class, w1Id);
            Assertions.assertEquals(4, w1StatusPaid);

            // 8. 发起提现单2（100.00） -> 审核进入 STATUS_PAYING(3) -> 回调 FAILED 转 STATUS_PAY_FAILED(5) -> 管理员驳回退钱
            MvcResult w2Res = mockMvc.perform(post("/api/v1/h5/finance/withdraw")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "bankCardId", bankCardId,
                                    "amount", new BigDecimal("100.00")
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            long w2Id = readData(w2Res).get("id").asLong();
            String w2OrderNo = readData(w2Res).get("orderNo").asText();

            mockMvc.perform(post("/api/v1/admin/finance/withdraw/" + w2Id + "/approve")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("channelCode", mockCode))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            String payoutFailSign = GatewayCryptoUtils.hmacSha256Hex(mockSecret, w2OrderNo + "|FAILED|" + ts);
            mockMvc.perform(post("/api/v1/public/finance/notify/" + mockCode)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "bizType", "WITHDRAW",
                                    "notifyId", "NTF_WDR_FAIL_" + suffix,
                                    "orderNo", w2OrderNo,
                                    "status", "FAILED",
                                    "errorMsg", "银行卡信息不符",
                                    "timestamp", ts,
                                    "sign", payoutFailSign
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(result -> Assertions.assertEquals("success", result.getResponse().getContentAsString()));

            Integer w2StatusFailed = jdbcTemplate.queryForObject(
                    "SELECT status FROM finance_withdraw_order WHERE id = ?", Integer.class, w2Id);
            Assertions.assertEquals(5, w2StatusFailed);

            mockMvc.perform(post("/api/v1/admin/finance/withdraw/" + w2Id + "/reject")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("remark", "代付失败驳回退款"))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            BigDecimal finalBalance = jdbcTemplate.queryForObject(
                    "SELECT balance FROM finance_wallet WHERE user_id = ?", BigDecimal.class, userId);
            Assertions.assertEquals(0, new BigDecimal("110.0000").compareTo(finalBalance));

            // 9. 校验回调日志分页接口
            mockMvc.perform(get("/api/v1/admin/finance/notify-logs")
                            .param("channelCode", mockCode)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.total").isNumber());
        } finally {
            if (mockChannelId != null) {
                jdbcTemplate.update("UPDATE finance_pay_channel SET status = 0 WHERE id = ?", mockChannelId);
            }
            if (hmacChannelId != null) {
                jdbcTemplate.update("UPDATE finance_pay_channel SET status = 0 WHERE id = ?", hmacChannelId);
            }
        }
    }

    private String loginAdmin(String username, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res).get("token").asText();
    }

    private JsonNode registerH5(String account, String ip) throws Exception {
        mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "password", "User@123456",
                                "nickname", account
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult loginRes = mockMvc.perform(post("/api/v1/h5/auth/login")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "password", "User@123456"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(loginRes);
    }

    private JsonNode readData(MvcResult result) throws Exception {
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.get("data");
    }
}
