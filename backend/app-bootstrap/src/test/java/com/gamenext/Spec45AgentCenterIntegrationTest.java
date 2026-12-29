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
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec45AgentCenterIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldSupportAgentApplicationsPartnerTiersProfitRebateCarryOverAndDirectQuery() throws Exception {
        String adminToken = loginAdmin();
        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);

        // 1. 注册代理与直属下级
        String agentAcc = "s45a_" + suffix;
        JsonNode agentReg = registerMember(agentAcc, null);
        Long agentId = agentReg.get("userId").asLong();
        String agentToken = agentReg.get("token").asText();
        String inviteCode = agentReg.get("inviteCode").asText();

        String subAcc = "s45s_" + suffix;
        JsonNode subReg = registerMember(subAcc, inviteCode);
        Long subId = subReg.get("userId").asLong();

        // 2. H5 提交代理申请 & 重复待审拦截
        MvcResult applyRes = mockMvc.perform(post("/api/v1/h5/growth/agent-apply")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "contactInfo", "@tg_" + suffix,
                                "promoPlan", "Telegram 社群矩阵推广"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long appId = readData(applyRes).get("id").asLong();
        Assertions.assertEquals("PENDING", readData(applyRes).get("status").asText());

        mockMvc.perform(post("/api/v1/h5/growth/agent-apply")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "contactInfo", "@tg_dup",
                                "promoPlan", "重复申请"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        // 3. 后台查询与审核通过
        MvcResult appListRes = mockMvc.perform(get("/api/v1/admin/growth/agent-applications")
                        .param("status", "PENDING")
                        .param("account", agentAcc)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Assertions.assertEquals(1, readData(appListRes).get("records").size());

        mockMvc.perform(post("/api/v1/admin/growth/agent-applications/" + appId + "/audit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "action", "APPROVE",
                                "auditRemark", "优质推广渠道"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 重复审核应失败
        mockMvc.perform(post("/api/v1/admin/growth/agent-applications/" + appId + "/audit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "action", "REJECT",
                                "auditRemark", "重复"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.not(0)));

        // 4. 合伙人阶梯 CRUD
        MvcResult tierListBefore = mockMvc.perform(get("/api/v1/admin/growth/partner-tiers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Assertions.assertTrue(readData(tierListBefore).size() >= 3);

        MvcResult createTierRes = mockMvc.perform(post("/api/v1/admin/growth/partner-tiers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "tierName", "测试阶梯_" + suffix,
                                "minActiveMembers", 1,
                                "minTeamBet", new BigDecimal("500.0000"),
                                "bonusAmount", new BigDecimal("66.0000"),
                                "sortOrder", 99,
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long tierId = readData(createTierRes).asLong();

        // 5. 准备下级充值、提现与两个周期的投注派彩数据（测试 Carry-Over 负盈利结转）
        YearMonth p1 = YearMonth.now(ZoneOffset.UTC).minusMonths(2);
        YearMonth p2 = YearMonth.now(ZoneOffset.UTC).minusMonths(1);
        LocalDateTime p1Time = p1.atDay(10).atTime(12, 0);
        LocalDateTime p2Time = p2.atDay(10).atTime(12, 0);

        // 下级充值 1000、提现 200
        jdbcTemplate.update(
                "INSERT INTO finance_recharge_order (order_no, user_id, amount, channel_name, status, create_time) VALUES (?, ?, ?, 'USDT', 1, ?)",
                "S45_R_" + suffix, subId, new BigDecimal("1000.0000"), p1Time
        );
        jdbcTemplate.update(
                "INSERT INTO finance_withdraw_order (order_no, user_id, bank_card_id, bank_snapshot_json, amount, status, create_time) VALUES (?, ?, 1, '{}', ?, 1, ?)",
                "S45_W_" + suffix, subId, new BigDecimal("200.0000"), p2Time
        );

        // 周期 1：下注 1000、派彩 1500 -> 净盈亏 -500 -> CARRY_OVER
        jdbcTemplate.update(
                "INSERT INTO game_third_round (round_order_no, user_id, game_code, provider_code, bet_amount, win_amount, outcome, status, create_time) VALUES (?, ?, 'AVIATOR', 'SPRIBE', ?, ?, 'WIN', 1, ?)",
                "S45_T1_" + suffix, subId, new BigDecimal("1000.0000"), new BigDecimal("1500.0000"), p1Time
        );
        // 周期 2：下注 2000、派彩 1200 -> 净盈亏 +800，抵扣上期 -500 -> 有效净盈利 +300，20% 返佣 = 60.0000
        jdbcTemplate.update(
                "INSERT INTO game_third_round (round_order_no, user_id, game_code, provider_code, bet_amount, win_amount, outcome, status, create_time) VALUES (?, ?, 'AVIATOR', 'SPRIBE', ?, ?, 'LOSE', 1, ?)",
                "S45_T2_" + suffix, subId, new BigDecimal("2000.0000"), new BigDecimal("1200.0000"), p2Time
        );

        // 6. H5 合伙人进度卡片
        JsonNode progress = readData(mockMvc.perform(get("/api/v1/h5/growth/partner-progress")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + agentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn());
        Assertions.assertEquals(1L, progress.get("directCount").asLong());
        Assertions.assertEquals(1L, progress.get("activeDirectCount").asLong());
        Assertions.assertEquals(0, progress.get("teamValidBet").decimalValue().compareTo(new BigDecimal("3000")));
        Assertions.assertEquals("APPROVED", progress.get("latestApplication").get("status").asText());

        boolean testTierReached = false;
        for (JsonNode t : progress.get("tiers")) {
            if (tierId.equals(t.get("id").asLong())) {
                testTierReached = t.get("reached").asBoolean();
                break;
            }
        }
        Assertions.assertTrue(testTierReached, "满足活跃与投注门槛的新阶梯应为已达标");

        // 删除临时测试阶梯
        mockMvc.perform(delete("/api/v1/admin/growth/partner-tiers/" + tierId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 7. 结算周期 1（负盈利结转）
        JsonNode settleP1 = readData(mockMvc.perform(post("/api/v1/admin/growth/profit-rebates/settle")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "periodKey", p1.toString(),
                                "rebateRate", new BigDecimal("0.2000"),
                                "dryRun", false
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn());
        JsonNode p1Item = findAgentItem(settleP1.get("items"), agentId);
        Assertions.assertNotNull(p1Item);
        Assertions.assertEquals("CARRY_OVER", p1Item.get("status").asText());
        Assertions.assertEquals(0, p1Item.get("netProfitLoss").decimalValue().compareTo(new BigDecimal("-500")));
        Assertions.assertEquals(0, p1Item.get("rebateAmount").decimalValue().compareTo(BigDecimal.ZERO));

        // 8. 周期 2 试算（dryRun=true，不写库不发钱）
        JsonNode dryRunP2 = readData(mockMvc.perform(post("/api/v1/admin/growth/profit-rebates/settle")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "periodKey", p2.toString(),
                                "rebateRate", new BigDecimal("0.2000"),
                                "dryRun", true
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn());
        Assertions.assertTrue(dryRunP2.get("dryRun").asBoolean());
        JsonNode p2DryItem = findAgentItem(dryRunP2.get("items"), agentId);
        Assertions.assertNotNull(p2DryItem);
        Assertions.assertEquals("SETTLED", p2DryItem.get("status").asText());
        Assertions.assertEquals(0, p2DryItem.get("carryOverPrev").decimalValue().compareTo(new BigDecimal("-500")));
        Assertions.assertEquals(0, p2DryItem.get("rebateAmount").decimalValue().compareTo(new BigDecimal("60")));

        Long dryCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM member_profit_rebate_record WHERE period_key = ? AND agent_user_id = ?",
                Long.class, p2.toString(), agentId
        );
        Assertions.assertEquals(0L, dryCount);

        // 9. 周期 2 正式结算 + 幂等重复结算
        mockMvc.perform(post("/api/v1/admin/growth/profit-rebates/settle")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "periodKey", p2.toString(),
                                "rebateRate", new BigDecimal("0.2000"),
                                "dryRun", false
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        BigDecimal walletAfterFirst = jdbcTemplate.queryForObject(
                "SELECT pending_amount FROM member_rebate_wallet WHERE user_id = ?",
                BigDecimal.class, agentId
        );
        Assertions.assertNotNull(walletAfterFirst);
        Assertions.assertEquals(0, walletAfterFirst.compareTo(new BigDecimal("60.0000")));

        JsonNode repeatP2 = readData(mockMvc.perform(post("/api/v1/admin/growth/profit-rebates/settle")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "periodKey", p2.toString(),
                                "rebateRate", new BigDecimal("0.2000"),
                                "dryRun", false
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn());
        Assertions.assertTrue(repeatP2.get("skippedCount").asInt() >= 1);

        BigDecimal walletAfterSecond = jdbcTemplate.queryForObject(
                "SELECT pending_amount FROM member_rebate_wallet WHERE user_id = ?",
                BigDecimal.class, agentId
        );
        Assertions.assertEquals(0, walletAfterSecond.compareTo(new BigDecimal("60.0000")));

        // 10. 台账分页查询
        JsonNode ledger = readData(mockMvc.perform(get("/api/v1/admin/growth/profit-rebates")
                        .param("periodKey", p2.toString())
                        .param("agentUserId", agentId.toString())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn());
        Assertions.assertEquals(1, ledger.get("records").size());
        Assertions.assertEquals(agentAcc, ledger.get("records").get(0).get("agentAccount").asText());

        // 11. 直属穿透查询
        JsonNode direct = readData(mockMvc.perform(get("/api/v1/admin/growth/direct-query")
                        .param("account", agentAcc)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn());
        Assertions.assertEquals(1L, direct.get("directCount").asLong());
        Assertions.assertEquals(1L, direct.get("teamCount").asLong());
        Assertions.assertEquals(0, direct.get("totalRecharge").decimalValue().compareTo(new BigDecimal("1000")));
        Assertions.assertEquals(0, direct.get("totalWithdraw").decimalValue().compareTo(new BigDecimal("200")));
        Assertions.assertEquals(0, direct.get("totalValidBet").decimalValue().compareTo(new BigDecimal("3000")));
        Assertions.assertEquals(0, direct.get("netProfitLoss").decimalValue().compareTo(new BigDecimal("300")));
        Assertions.assertEquals(0, direct.get("profitRebate").decimalValue().compareTo(new BigDecimal("60")));
        Assertions.assertEquals(1, direct.get("directMembers").size());
    }

    private JsonNode findAgentItem(JsonNode items, Long agentId) {
        for (JsonNode item : items) {
            if (agentId.equals(item.get("agentUserId").asLong())) {
                return item;
            }
        }
        return null;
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

    private JsonNode registerMember(String account, String inviteCode) throws Exception {
        Map<String, Object> body = inviteCode == null
                ? Map.of("account", account, "password", "Pass@1234", "nickname", account)
                : Map.of("account", account, "password", "Pass@1234", "nickname", account, "inviteCode", inviteCode);
        MvcResult res = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res);
    }

    private JsonNode readData(MvcResult res) throws Exception {
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
    }
}
