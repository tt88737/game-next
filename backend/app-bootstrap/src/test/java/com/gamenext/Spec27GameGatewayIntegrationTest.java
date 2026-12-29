package com.gamenext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.game.gateway.StandardSeamlessProviderAdapter;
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
import java.time.Instant;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec27GameGatewayIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldSupportGameLaunchSeamlessCallbacksIdempotencyAndErrorLogs() throws Exception {
        String adminToken = loginAdmin("admin", "Admin@123");
        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);
        String providerCode = "GW_" + suffix;
        String gameCode = "GW_SLOT_" + suffix;
        String apiSecret = "api_sec_" + suffix + "_9876";
        String callbackSecret = "cb_sec_" + suffix + "_1234";

        // 1. 后台创建真实 Seamless 厂商与游戏目录（校验密钥掩码回显）
        MvcResult createProviderRes = mockMvc.perform(post("/api/v1/admin/game/providers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("providerCode", providerCode),
                                Map.entry("providerName", "GatewayTestProvider"),
                                Map.entry("apiGateway", "https://gw.test.local"),
                                Map.entry("merchantCode", "MCH_" + suffix),
                                Map.entry("feeRate", new BigDecimal("0.1000")),
                                Map.entry("sortOrder", 99),
                                Map.entry("status", 1),
                                Map.entry("walletMode", "SEAMLESS"),
                                Map.entry("appId", "APP_" + suffix),
                                Map.entry("apiSecret", apiSecret),
                                Map.entry("callbackSecret", callbackSecret),
                                Map.entry("ipWhitelist", "10.27.27.10"),
                                Map.entry("currency", "BRL"),
                                Map.entry("lang", "en")
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long providerId = readData(createProviderRes).asLong();

        MvcResult providersRes = mockMvc.perform(get("/api/v1/admin/game/providers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode providerNode = null;
        for (JsonNode item : readData(providersRes)) {
            if (providerCode.equals(item.get("providerCode").asText())) {
                providerNode = item;
                break;
            }
        }
        Assertions.assertNotNull(providerNode);
        Assertions.assertEquals("****9876", providerNode.get("apiSecret").asText());
        Assertions.assertEquals("****1234", providerNode.get("callbackSecret").asText());

        // 回传掩码时不覆盖原密钥
        mockMvc.perform(put("/api/v1/admin/game/providers/" + providerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("providerCode", providerCode),
                                Map.entry("providerName", "GatewayTestProvider"),
                                Map.entry("apiGateway", "https://gw.test.local"),
                                Map.entry("merchantCode", "MCH_" + suffix),
                                Map.entry("feeRate", new BigDecimal("0.1000")),
                                Map.entry("sortOrder", 99),
                                Map.entry("status", 1),
                                Map.entry("walletMode", "SEAMLESS"),
                                Map.entry("appId", "APP_" + suffix),
                                Map.entry("apiSecret", "****9876"),
                                Map.entry("callbackSecret", "****1234"),
                                Map.entry("ipWhitelist", "10.27.27.10")
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 新增游戏目录
        mockMvc.perform(post("/api/v1/admin/game/third/catalog")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "gameCode", gameCode,
                                "providerCode", providerCode,
                                "categoryCode", "SLOT",
                                "gameName", "Gateway Test Slot",
                                "coverUrl", "/assets/games/test.png",
                                "status", 1,
                                "sortOrder", 99,
                                "externalGameId", "EXT_" + suffix,
                                "supportDemo", 1,
                                "deviceType", "ALL"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 2. 注册 H5 会员并人工加款 200.00
        String memberName = "s27_u_" + suffix;
        JsonNode memberNode = registerH5(memberName, "10.27.27.1");
        long userId = memberNode.get("userId").asLong();
        String h5Token = memberNode.get("token").asText();

        mockMvc.perform(post("/api/v1/admin/finance/manual-adjust")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", userId,
                                "adjustType", "ADD",
                                "amount", new BigDecimal("200.00"),
                                "remark", "Spec27测试上分"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 3. H5 启动游戏：GAME_SIM 返回 sim=true，真实厂商返回 launchUrl 与 sessionId
        mockMvc.perform(post("/api/v1/h5/game/third/launch")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "gameCode", "CRASH",
                                "mode", "DEMO"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.sim").value(true))
                .andExpect(jsonPath("$.data.sessionId").isNotEmpty());

        MvcResult launchRes = mockMvc.perform(post("/api/v1/h5/game/third/launch")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "gameCode", gameCode,
                                "mode", "REAL",
                                "device", "H5",
                                "returnUrl", "https://h5.test.local/home"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.sim").value(false))
                .andExpect(jsonPath("$.data.launchUrl").isNotEmpty())
                .andReturn();
        String sessionId = readData(launchRes).get("sessionId").asText();

        // 4. 回调异常场景：非白名单 IP 与错误签名均被拒绝并记录 third_api_error_log
        String balBody = objectMapper.writeValueAsString(Map.of("sessionId", sessionId));
        long ts = Instant.now().getEpochSecond();
        String validBalSign = StandardSeamlessProviderAdapter.hmacSha256Hex(callbackSecret, ts + "." + balBody);

        MvcResult ipFailRes = mockMvc.perform(post("/api/v1/callback/game/" + providerCode + "/balance")
                        .header("X-Forwarded-For", "192.168.1.99")
                        .header("X-Timestamp", String.valueOf(ts))
                        .header("X-Signature", validBalSign)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(balBody))
                .andExpect(status().isOk())
                .andReturn();
        Assertions.assertNotEquals(0, objectMapper.readTree(ipFailRes.getResponse().getContentAsString()).get("code").asInt());

        MvcResult signFailRes = mockMvc.perform(post("/api/v1/callback/game/" + providerCode + "/balance")
                        .header("X-Forwarded-For", "10.27.27.10")
                        .header("X-Timestamp", String.valueOf(ts))
                        .header("X-Signature", "invalid-signature")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(balBody))
                .andExpect(status().isOk())
                .andReturn();
        Assertions.assertNotEquals(0, objectMapper.readTree(signFailRes.getResponse().getContentAsString()).get("code").asInt());

        // 5. 正常 balance 回调
        mockMvc.perform(post("/api/v1/callback/game/" + providerCode + "/balance")
                        .header("X-Forwarded-For", "10.27.27.10")
                        .header("X-Timestamp", String.valueOf(ts))
                        .header("X-Signature", validBalSign)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(balBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.balance").value(200.0));

        // 6. bet 回调 + 严格幂等重放
        String round1 = "R1_" + suffix;
        String betTx1 = "TX_BET_1_" + suffix;
        String betBody1 = objectMapper.writeValueAsString(Map.of(
                "externalTxId", betTx1,
                "roundOrderNo", round1,
                "externalRoundId", "EXT_" + round1,
                "sessionId", sessionId,
                "gameCode", gameCode,
                "amount", new BigDecimal("50.00")
        ));
        performSignedCallback(providerCode, "bet", callbackSecret, betBody1)
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.balance").value(150.0))
                .andExpect(jsonPath("$.idempotent").value(false));

        performSignedCallback(providerCode, "bet", callbackSecret, betBody1)
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.balance").value(150.0))
                .andExpect(jsonPath("$.idempotent").value(true));

        // 7. settle 回调 + 严格幂等重放
        String settleTx1 = "TX_SET_1_" + suffix;
        String settleBody1 = objectMapper.writeValueAsString(Map.of(
                "externalTxId", settleTx1,
                "roundOrderNo", round1,
                "externalRoundId", "EXT_" + round1,
                "userId", userId,
                "gameCode", gameCode,
                "winAmount", new BigDecimal("120.00")
        ));
        performSignedCallback(providerCode, "settle", callbackSecret, settleBody1)
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.balance").value(270.0))
                .andExpect(jsonPath("$.idempotent").value(false));

        performSignedCallback(providerCode, "settle", callbackSecret, settleBody1)
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.balance").value(270.0))
                .andExpect(jsonPath("$.idempotent").value(true));

        // 8. 新局 bet + cancel 撤单退款 + 严格幂等重放
        String round2 = "R2_" + suffix;
        String betBody2 = objectMapper.writeValueAsString(Map.of(
                "externalTxId", "TX_BET_2_" + suffix,
                "roundOrderNo", round2,
                "sessionId", sessionId,
                "gameCode", gameCode,
                "amount", new BigDecimal("30.00")
        ));
        performSignedCallback(providerCode, "bet", callbackSecret, betBody2)
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.balance").value(240.0));

        String cancelBody2 = objectMapper.writeValueAsString(Map.of(
                "externalTxId", "TX_CANCEL_2_" + suffix,
                "roundOrderNo", round2,
                "sessionId", sessionId,
                "gameCode", gameCode,
                "amount", new BigDecimal("30.00")
        ));
        performSignedCallback(providerCode, "cancel", callbackSecret, cancelBody2)
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.balance").value(270.0))
                .andExpect(jsonPath("$.idempotent").value(false));

        performSignedCallback(providerCode, "cancel", callbackSecret, cancelBody2)
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.balance").value(270.0))
                .andExpect(jsonPath("$.idempotent").value(true));

        // 9. 后台查询三方 API 故障日志
        mockMvc.perform(get("/api/v1/admin/game/third-error-logs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("providerCode", providerCode))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(2));
    }

    private org.springframework.test.web.servlet.ResultActions performSignedCallback(
            String providerCode, String action, String secret, String body) throws Exception {
        long ts = Instant.now().getEpochSecond();
        String sign = StandardSeamlessProviderAdapter.hmacSha256Hex(secret, ts + "." + body);
        return mockMvc.perform(post("/api/v1/callback/game/" + providerCode + "/" + action)
                        .header("X-Forwarded-For", "10.27.27.10")
                        .header("X-Timestamp", String.valueOf(ts))
                        .header("X-Signature", sign)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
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
