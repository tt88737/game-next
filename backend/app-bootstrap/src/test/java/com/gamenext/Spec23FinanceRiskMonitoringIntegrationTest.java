package com.gamenext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec23FinanceRiskMonitoringIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldSupportWithdrawLockAutoWithdrawAndRiskMonitoringPenalty() throws Exception {
        String superToken = loginAdmin("admin", "Admin@123");

        // 1. 校验 V21 菜单与权限
        MvcResult treeRes = mockMvc.perform(get("/api/v1/admin/system/menus/tree")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String treeJson = readData(treeRes).toString();
        Assertions.assertTrue(treeJson.contains("member:monitor:list"));
        Assertions.assertTrue(treeJson.contains("member:monitor:save"));

        // 2. 创建第二个管理员（具备提现审核权限）用于测试锁单防并发重审
        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);
        String admin2Name = "fin_auditor_" + suffix;
        mockMvc.perform(post("/api/v1/admin/system/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", admin2Name,
                                "password", "Admin@123",
                                "nickname", "财务审核员2",
                                "roleIds", List.of(1)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        String admin2Token = loginAdmin(admin2Name, "Admin@123");

        // 3. 注册两个 H5 会员（同 IP 登录，便于验证反刷监控），并充值、绑卡
        String member1Name = "s23_u1_" + suffix;
        String member2Name = "s23_u2_" + suffix;
        JsonNode m1 = registerH5(member1Name, "10.23.23.99");
        JsonNode m2 = registerH5(member2Name, "10.23.23.99");
        long userId1 = m1.get("userId").asLong();
        long userId2 = m2.get("userId").asLong();
        String h5Token1 = m1.get("token").asText();

        // 人工加款 1000.00 给会员1
        mockMvc.perform(post("/api/v1/admin/finance/manual-adjust")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", userId1,
                                "adjustType", "ADD",
                                "amount", new BigDecimal("1000.00"),
                                "remark", "Spec23测试加款"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 会员1绑定银行卡
        MvcResult bankRes = mockMvc.perform(post("/api/v1/h5/finance/bank-cards")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "accountType", "BANK",
                                "bankName", "招商银行",
                                "accountName", "测试会员一",
                                "cardNo", "62258801" + suffix
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long bankCardId = readData(bankRes).asLong();

        // 4. R1-A: 提现锁单、防并发重审、解锁
        MvcResult w1Res = mockMvc.perform(post("/api/v1/h5/finance/withdraw")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bankCardId", bankCardId,
                                "amount", new BigDecimal("120.00"),
                                "remark", "正常人工提现"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.status").value(0))
                .andReturn();
        long withdrawId1 = readData(w1Res).get("id").asLong();

        // admin2 锁单
        mockMvc.perform(post("/api/v1/admin/finance/withdraws/" + withdrawId1 + "/lock")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // superToken 尝试抢锁 -> 拒绝
        mockMvc.perform(post("/api/v1/admin/finance/withdraws/" + withdrawId1 + "/lock")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000))
                .andExpect(jsonPath("$.message").value("该订单已被其他审核员锁定"));

        // superToken 尝试越权审核 -> 拒绝
        mockMvc.perform(post("/api/v1/admin/finance/withdraw/" + withdrawId1 + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000))
                .andExpect(jsonPath("$.message").value("该订单已被其他审核员锁定"));

        // admin2 解锁后，superToken 可锁定并审核通过
        mockMvc.perform(post("/api/v1/admin/finance/withdraws/" + withdrawId1 + "/unlock")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/admin/finance/withdraw/" + withdrawId1 + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("remark", "解锁后审核通过"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 5. R1-B: 自动出款配置与触发
        mockMvc.perform(get("/api/v1/admin/finance/withdraws/auto-config")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.enabled").value(false));

        try {
            mockMvc.perform(put("/api/v1/admin/finance/withdraws/auto-config")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "enabled", true,
                                    "maxAmount", new BigDecimal("150.00")
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            // 低于阈值且无黑名单 -> 自动出款 APPROVED
            MvcResult autoWRes = mockMvc.perform(post("/api/v1/h5/finance/withdraw")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token1)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "bankCardId", bankCardId,
                                    "amount", new BigDecimal("100.00")
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.status").value(1))
                    .andReturn();
            Assertions.assertTrue(readData(autoWRes).get("remark").asText().contains("自动出款"));

            // 超过阈值 -> 保持 PENDING
            mockMvc.perform(post("/api/v1/h5/finance/withdraw")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token1)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "bankCardId", bankCardId,
                                    "amount", new BigDecimal("200.00")
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.status").value(0));

            // 6. R2: 反刷监控、大额派奖监控与违规处罚
            MvcResult brushRes = mockMvc.perform(get("/api/v1/admin/member/monitoring/brush")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            String brushJson = readData(brushRes).toString();
            Assertions.assertTrue(brushJson.contains(member1Name));
            Assertions.assertTrue(brushJson.contains(member2Name));
            Assertions.assertTrue(brushJson.contains("同IP多账号"));

            // 写入一条大额派奖三方注单，验证 /payouts 查询
            jdbcTemplate.update(
                    "INSERT INTO game_third_round (round_order_no, user_id, game_code, provider_code, bet_amount, win_amount, outcome, status, create_time) " +
                            "VALUES (?, ?, 'PG_MAHJONG', 'PG', 100.0000, 888.0000, 'WIN', 1, CURRENT_TIMESTAMP)",
                    "TRD_S23_" + suffix, userId1
            );

            MvcResult payoutsRes = mockMvc.perform(get("/api/v1/admin/member/monitoring/payouts?minAmount=500")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            String payoutsJson = readData(payoutsRes).toString();
            Assertions.assertTrue(payoutsJson.contains(member1Name));
            Assertions.assertTrue(payoutsJson.contains("PG_MAHJONG"));
            Assertions.assertTrue(payoutsJson.contains("888"));

            // 执行违规处罚（扣款 50 + 加入 BETTING 黑名单）
            BigDecimal balanceBefore = jdbcTemplate.queryForObject(
                    "SELECT balance FROM finance_wallet WHERE user_id = ?", BigDecimal.class, userId1);

            mockMvc.perform(post("/api/v1/admin/member/monitoring/penalties")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "userId", userId1,
                                    "penaltyType", "BRUSH_DEDUCT",
                                    "amountDeducted", new BigDecimal("50.00"),
                                    "reason", "同IP反刷处罚",
                                    "addToBlacklist", true
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            BigDecimal balanceAfter = jdbcTemplate.queryForObject(
                    "SELECT balance FROM finance_wallet WHERE user_id = ?", BigDecimal.class, userId1);
            Assertions.assertEquals(0, balanceBefore.subtract(new BigDecimal("50.00")).compareTo(balanceAfter));

            // 校验黑名单已生效，且黑名单会员不再触发自动出款
            Integer blacklistCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM member_blacklist WHERE user_id = ? AND block_type = 'BETTING' AND status = 1",
                    Integer.class, userId1);
            Assertions.assertEquals(1, blacklistCount);

            mockMvc.perform(post("/api/v1/h5/finance/withdraw")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token1)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "bankCardId", bankCardId,
                                    "amount", new BigDecimal("100.00")
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.status").value(0));

            // 分页查询处罚记录
            MvcResult penaltiesRes = mockMvc.perform(get("/api/v1/admin/member/monitoring/penalties?page=1&size=15")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            Assertions.assertTrue(readData(penaltiesRes).toString().contains("同IP反刷处罚"));

            // 验证 FREEZE 处罚冻结会员账号 (member_user.status = 0)
            mockMvc.perform(post("/api/v1/admin/member/monitoring/penalties")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "userId", userId2,
                                    "penaltyType", "FREEZE",
                                    "amountDeducted", BigDecimal.ZERO,
                                    "reason", "同IP反刷冻结账号",
                                    "addToBlacklist", false
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            Integer user2Status = jdbcTemplate.queryForObject(
                    "SELECT status FROM member_user WHERE id = ?", Integer.class, userId2);
            Assertions.assertEquals(0, user2Status);
        } finally {
            // 还原全局自动出款开关，避免影响其他测试
            mockMvc.perform(put("/api/v1/admin/finance/withdraws/auto-config")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of(
                            "enabled", false,
                            "maxAmount", new BigDecimal("100.00")
                    ))));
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
