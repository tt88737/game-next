package com.gamenext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.finance.service.FinanceRechargeService;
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
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec37WaveABackendIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private FinanceRechargeService financeRechargeService;

    @Test
    void shouldSupportWaveAChannelsMallJackpotAndUnrechargedFilter() throws Exception {
        String adminToken = loginAdmin();
        String suffix = String.valueOf(System.currentTimeMillis() % 100000);

        // 1. 公开奖池与爆奖播报接口（免登录可访问）
        MvcResult tickerRes = mockMvc.perform(get("/api/v1/h5/public/jackpot-ticker"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode tickerData = readData(tickerRes);
        Assertions.assertTrue(tickerData.get("jackpotPool").decimalValue().compareTo(BigDecimal.ZERO) > 0);
        Assertions.assertTrue(tickerData.get("winners").size() >= 5);

        // 2. 支付通道权重、阶梯加赠、熔断与手动重置
        String channelCode = "WAVEA_" + suffix;
        Map<String, Object> channelReq = Map.ofEntries(
                Map.entry("channelCode", channelCode),
                Map.entry("channelName", "WaveA阶梯通道" + suffix),
                Map.entry("channelType", "USDT"),
                Map.entry("bizScene", "RECHARGE"),
                Map.entry("gatewayCode", "OFFLINE"),
                Map.entry("currency", "CNY"),
                Map.entry("minAmount", 100),
                Map.entry("maxAmount", 50000),
                Map.entry("bonusRate", 0.01),
                Map.entry("weight", 88),
                Map.entry("failThreshold", 2),
                Map.entry("bonusTiersJson", "[{\"minAmount\":500,\"bonusRate\":0.02},{\"minAmount\":2000,\"bonusRate\":0.03}]"),
                Map.entry("sortOrder", 99),
                Map.entry("status", 1)
        );
        MvcResult createChannelRes = mockMvc.perform(post("/api/v1/admin/finance/channels")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(channelReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long channelId = readData(createChannelRes).asLong();

        String parentAccount = "wa_p_" + suffix;
        String parentToken = registerAndLogin(parentAccount, null);
        Long parentId = jdbcTemplate.queryForObject(
                "SELECT id FROM member_user WHERE account = ?", Long.class, parentAccount);

        // 充值 2000 命中 3% 阶梯加赠 -> bonusAmount = 60.0000
        MvcResult orderRes = mockMvc.perform(post("/api/v1/h5/finance/recharge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", 2000,
                                "channelCode", channelCode
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.bonusAmount").value(60.0))
                .andReturn();
        long orderId = readData(orderRes).get("id").asLong();

        // 审核通过入账
        mockMvc.perform(post("/api/v1/admin/finance/recharge/" + orderId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 列表查询含 successRate24h 与 circuitOpen
        MvcResult channelsRes = mockMvc.perform(get("/api/v1/admin/finance/channels")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode matchedNode = null;
        for (JsonNode n : readData(channelsRes)) {
            if (n.get("id").asLong() == channelId) {
                matchedNode = n;
                break;
            }
        }
        Assertions.assertNotNull(matchedNode);
        Assertions.assertEquals(88, matchedNode.get("weight").asInt());
        Assertions.assertEquals(100.0, matchedNode.get("successRate24h").asDouble(), 0.1);
        Assertions.assertFalse(matchedNode.get("circuitOpen").asBoolean());

        // 连续失败 2 次触发熔断
        financeRechargeService.recordChannelFailure(channelId);
        financeRechargeService.recordChannelFailure(channelId);

        mockMvc.perform(post("/api/v1/h5/finance/recharge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", 500,
                                "channelCode", channelCode
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000))
                .andExpect(jsonPath("$.message").value("该通道临时维护，请选择其他通道"));

        // 手动重置熔断
        mockMvc.perform(post("/api/v1/admin/finance/channels/" + channelId + "/reset-circuit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 重置后可正常下单
        mockMvc.perform(post("/api/v1/h5/finance/recharge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", 500,
                                "channelCode", channelCode
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.bonusAmount").value(10.0));

        // 3. 推广下级「未首充待催单」筛选
        String inviteCode = jdbcTemplate.queryForObject(
                "SELECT invite_code FROM member_user WHERE id = ?", String.class, parentId);
        String childUnrecharged = "wa_c1_" + suffix;
        registerAndLogin(childUnrecharged, inviteCode);
        String childRecharged = "wa_c2_" + suffix;
        String childRechargedToken = registerAndLogin(childRecharged, inviteCode);

        // 为 childRecharged 充值并审核通过
        MvcResult childOrderRes = mockMvc.perform(post("/api/v1/h5/finance/recharge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + childRechargedToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", 100,
                                "channelCode", channelCode
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long childOrderId = readData(childOrderRes).get("id").asLong();
        mockMvc.perform(post("/api/v1/admin/finance/recharge/" + childOrderId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult subFilteredRes = mockMvc.perform(get("/api/v1/h5/growth/team/subordinates")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken)
                        .param("level", "1")
                        .param("onlyUnrecharged", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode subRecords = readData(subFilteredRes).get("records");
        Assertions.assertEquals(1, subRecords.size());
        Assertions.assertEquals(0, BigDecimal.ZERO.compareTo(subRecords.get(0).get("totalDeposit").decimalValue()));

        // 4. 积分夺宝售罄自动开新一期
        jdbcTemplate.update(
                "INSERT INTO mall_score_account (user_id, score, total_earned, update_time) VALUES (?, 1000, 1000, NOW()) " +
                        "ON DUPLICATE KEY UPDATE score = 1000",
                parentId);
        MvcResult createRaffleRes = mockMvc.perform(post("/api/v1/admin/mall/products/create")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "WaveA夺宝（第1期）",
                                "kind", 2,
                                "coverUrl", "/assets/mall/cash-treasure.svg",
                                "scoreCost", 10,
                                "stock", 1,
                                "taskNum", 2,
                                "prizeCash", 20
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long raffleId = readData(createRaffleRes).get("id").asLong();

        mockMvc.perform(post("/api/v1/h5/mall/raffle/buy")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "productId", raffleId,
                                "quantity", 2
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.drawn").value(true));

        Integer nextCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_product WHERE title = 'WaveA夺宝（第2期）' AND status = 0 AND sold_num = 0",
                Integer.class);
        Assertions.assertNotNull(nextCount);
        Assertions.assertTrue(nextCount >= 1);
    }

    private String loginAdmin() throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "admin",
                                "password", "Admin@123"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res).get("token").asText();
    }

    private String registerAndLogin(String account, String inviteCode) throws Exception {
        Map<String, Object> body = inviteCode == null
                ? Map.of("account", account, "password", "Pass@1234", "nickname", account)
                : Map.of("account", account, "password", "Pass@1234", "nickname", account, "inviteCode", inviteCode);
        MvcResult res = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res).get("token").asText();
    }

    private JsonNode readData(MvcResult res) throws Exception {
        JsonNode root = objectMapper.readTree(res.getResponse().getContentAsString());
        return root.get("data");
    }
}
