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
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec32LegacyHighValueAdminIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldVerifySpec32LegacyHighValueAdminApis() throws Exception {
        // 1. 校验 V29 迁移表、预置数据与菜单权限授权
        Integer woCfgCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ops_work_order_config", Integer.class);
        Assertions.assertTrue(woCfgCount != null && woCfgCount >= 3);

        Integer jackpotRuleCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM act_super_jackpot_rule", Integer.class);
        Assertions.assertTrue(jackpotRuleCount != null && jackpotRuleCount >= 3);

        Integer menuCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_menu WHERE id IN (72,73,74,75,76,77,148,149,150,151,152,153)",
                Integer.class);
        Assertions.assertEquals(12, menuCount);

        Integer roleMenuCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_role_menu WHERE role_id = 1 AND menu_id IN (72,73,74,75,76,77,148,149,150,151,152,153)",
                Integer.class);
        Assertions.assertEquals(12, roleMenuCount);

        String adminToken = loginAdmin("admin", "Admin@123");
        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);
        String account1 = "spec32a" + suffix;
        String account2 = "spec32b" + suffix;

        Long userId1 = registerH5(account1, "Pass@123456").get("userId").asLong();
        Long userId2 = registerH5(account2, "Pass@123456").get("userId").asLong();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        // 2. module-game: 三方注单、流水、滞留余额回收、TRX 区块溯源
        String roundOrderNo = "RND32" + suffix;
        jdbcTemplate.update(
                "INSERT INTO game_third_round (round_order_no, user_id, game_code, provider_code, bet_amount, win_amount, outcome, status, external_round_id, valid_bet_amount, currency, create_time, settle_time) " +
                        "VALUES (?, ?, 'FORTUNE_TIGER', 'PG_SOFT', 50.0000, 120.0000, 'WIN', 1, ?, 50.0000, 'BRL', ?, ?)",
                roundOrderNo, userId1, "EXT_RND_" + suffix, Timestamp.valueOf(now), Timestamp.valueOf(now));

        String extTxId = "TX32" + suffix;
        jdbcTemplate.update(
                "INSERT INTO game_third_tx (provider_code, external_tx_id, round_order_no, external_round_id, user_id, game_code, action, amount, balance_after, status, create_time) " +
                        "VALUES ('PG_SOFT', ?, ?, ?, ?, 'FORTUNE_TIGER', 'bet_and_settle', 50.0000, 170.0000, 1, ?)",
                extTxId, roundOrderNo, "EXT_RND_" + suffix, userId1, Timestamp.valueOf(now));

        mockMvc.perform(get("/api/v1/admin/game/third/bets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("page", "1")
                        .param("size", "10")
                        .param("categoryCode", "SLOT")
                        .param("providerCode", "PG_SOFT")
                        .param("username", account1)
                        .param("roundOrderNo", roundOrderNo)
                        .param("outcome", "WIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].roundOrderNo").value(roundOrderNo))
                .andExpect(jsonPath("$.data.records[0].categoryCode").value("SLOT"))
                .andExpect(jsonPath("$.data.records[0].username").value(account1));

        mockMvc.perform(get("/api/v1/admin/game/third/txs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("providerCode", "PG_SOFT")
                        .param("roundOrderNo", roundOrderNo)
                        .param("externalTxId", extTxId)
                        .param("action", "bet_and_settle"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].externalTxId").value(extTxId));

        // 插入滞留余额并测试回收
        jdbcTemplate.update(
                "INSERT INTO game_third_wallet_balance (user_id, provider_code, balance, update_time) VALUES (?, 'SPRIBE', 88.5000, ?)",
                userId1, Timestamp.valueOf(now));
        Long strandedId = jdbcTemplate.queryForObject(
                "SELECT id FROM game_third_wallet_balance WHERE user_id = ? AND provider_code = 'SPRIBE'",
                Long.class, userId1);

        mockMvc.perform(get("/api/v1/admin/game/third/stranded-balances")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("userId", String.valueOf(userId1))
                        .param("providerCode", "SPRIBE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].username").value(account1));

        mockMvc.perform(post("/api/v1/admin/game/third/recover-balance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("ids", List.of(strandedId)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.recoveredCount").value(1))
                .andExpect(jsonPath("$.data.totalAmount").value(88.5));

        BigDecimal balanceAfterRecovery = jdbcTemplate.queryForObject(
                "SELECT balance FROM finance_wallet WHERE user_id = ?", BigDecimal.class, userId1);
        Assertions.assertEquals(0, new BigDecimal("88.5000").compareTo(balanceAfterRecovery));

        BigDecimal strandedAfter = jdbcTemplate.queryForObject(
                "SELECT balance FROM game_third_wallet_balance WHERE id = ?", BigDecimal.class, strandedId);
        Assertions.assertEquals(0, BigDecimal.ZERO.compareTo(strandedAfter));

        Integer recoveryLedgerCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM finance_wallet_ledger WHERE user_id = ? AND biz_type = 'THIRD_RECOVERY'",
                Integer.class, userId1);
        Assertions.assertEquals(1, recoveryLedgerCount);

        mockMvc.perform(get("/api/v1/admin/game/third/recovery-logs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("userId", String.valueOf(userId1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].providerCode").value("SPRIBE"));

        // TRX_WINGO 区块溯源测试（一条带真实 JSON，一条为空走确定性兜底）
        String issueReal = "TRXREAL" + suffix;
        String issueSim = "TRXSIM" + suffix;
        jdbcTemplate.update(
                "INSERT INTO game_lottery_issue (game_kind, room_code, issue_no, status, draw_result, draw_detail_json, open_time, close_time, draw_time) " +
                        "VALUES ('TRX_WINGO', '401', ?, 2, '5', '{\"blockHeight\":68123456,\"blockHash\":\"00000000040f8abc123\"}', ?, ?, ?)",
                issueReal, Timestamp.valueOf(now), Timestamp.valueOf(now), Timestamp.valueOf(now));
        jdbcTemplate.update(
                "INSERT INTO game_lottery_issue (game_kind, room_code, issue_no, status, draw_result, draw_detail_json, open_time, close_time, draw_time) " +
                        "VALUES ('TRX_WINGO', '401', ?, 2, '8', '', ?, ?, ?)",
                issueSim, Timestamp.valueOf(now), Timestamp.valueOf(now), Timestamp.valueOf(now));

        mockMvc.perform(get("/api/v1/admin/game/lottery/trx-blocks")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("issueNo", issueReal))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records[0].blockHeight").value(68123456))
                .andExpect(jsonPath("$.data.records[0].blockHash").value("00000000040f8abc123"))
                .andExpect(jsonPath("$.data.records[0].simulated").value(false));

        mockMvc.perform(get("/api/v1/admin/game/lottery/trx-blocks")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("issueNo", issueSim))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records[0].simulated").value(true))
                .andExpect(jsonPath("$.data.records[0].blockHash").isNotEmpty());

        // 3. module-finance: 批量发放优惠与台账
        MvcResult batchRes = mockMvc.perform(post("/api/v1/admin/finance/discounts/batch-grant")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "discountType", "VIP_GIFT",
                                "turnoverMultiplier", 2.0,
                                "remark", "Spec32批量测试",
                                "items", List.of(
                                        Map.of("userId", userId1, "amount", 100.00),
                                        Map.of("username", account2, "amount", 50.00),
                                        Map.of("username", "not_exist_" + suffix, "amount", 20.00)
                                )))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.successCount").value(2))
                .andExpect(jsonPath("$.data.failCount").value(1))
                .andReturn();
        String batchNo = readData(batchRes).get("batchNo").asText();

        BigDecimal user2Bal = jdbcTemplate.queryForObject(
                "SELECT balance FROM finance_wallet WHERE user_id = ?", BigDecimal.class, userId2);
        BigDecimal user2Turnover = jdbcTemplate.queryForObject(
                "SELECT required_turnover FROM finance_wallet WHERE user_id = ?", BigDecimal.class, userId2);
        Assertions.assertEquals(0, new BigDecimal("50.0000").compareTo(user2Bal));
        Assertions.assertEquals(0, new BigDecimal("100.0000").compareTo(user2Turnover));

        mockMvc.perform(get("/api/v1/admin/finance/discounts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("batchNo", batchNo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(2));

        // 4. module-system: UTR 掉单补单与工单分类配置
        MvcResult createRplRes = mockMvc.perform(post("/api/v1/admin/ops/replenishments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", account2,
                                "utrNo", "UTR32" + suffix,
                                "channelCode", "UPI_FAST",
                                "amount", 200.00))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn();
        Long rplId = readData(createRplRes).get("id").asLong();

        mockMvc.perform(get("/api/v1/admin/ops/replenishments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("utrNo", "UTR32" + suffix))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.pendingCount").isNumber())
                .andExpect(jsonPath("$.data.todayCount").isNumber());

        mockMvc.perform(post("/api/v1/admin/ops/replenishments/" + rplId + "/audit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "action", "APPROVE",
                                "auditRemark", "核对银行回执通过"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 重复审核应失败
        mockMvc.perform(post("/api/v1/admin/ops/replenishments/" + rplId + "/audit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("action", "REJECT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50001));

        BigDecimal user2BalAfterUtr = jdbcTemplate.queryForObject(
                "SELECT balance FROM finance_wallet WHERE user_id = ?", BigDecimal.class, userId2);
        Assertions.assertEquals(0, new BigDecimal("250.0000").compareTo(user2BalAfterUtr));

        // 工单分类配置 CRUD
        MvcResult saveWoCfgRes = mockMvc.perform(post("/api/v1/admin/ops/work-order-configs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryCode", "TEST_CAT_" + suffix,
                                "categoryName", "测试分类",
                                "slaMinutes", 20,
                                "autoReply", "自动回复",
                                "sortOrder", 9,
                                "status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long woCfgId = readData(saveWoCfgRes).get("id").asLong();

        mockMvc.perform(get("/api/v1/admin/ops/work-order-configs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(delete("/api/v1/admin/ops/work-order-configs/" + woCfgId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 5. module-activity: 超级大奖规则 CRUD 与领奖记录查询
        MvcResult saveRuleRes = mockMvc.perform(post("/api/v1/admin/activity/super-jackpot/rules")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ruleName", "测试超级大奖规则",
                                "gameCode", "AVIATOR",
                                "minBetAmount", 15.00,
                                "minMultiplier", 30.00,
                                "bonusAmount", 99.00,
                                "sortOrder", 10,
                                "status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long ruleId = readData(saveRuleRes).get("id").asLong();

        mockMvc.perform(get("/api/v1/admin/activity/super-jackpot/rules")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(delete("/api/v1/admin/activity/super-jackpot/rules/" + ruleId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        jdbcTemplate.update(
                "INSERT INTO act_super_jackpot (user_id, game_code, bet_amount, win_multiplier, bonus_amount, status, created_at) " +
                        "VALUES (?, 'AVIATOR', 25.0000, 35.00, 188.0000, 'CLAIMABLE', ?)",
                userId1, Timestamp.valueOf(now));

        mockMvc.perform(get("/api/v1/admin/activity/super-jackpot/records")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("status", "CLAIMABLE")
                        .param("userId", String.valueOf(userId1))
                        .param("gameCode", "AVIATOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].username").value(account1));
    }

    private String loginAdmin(String username, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res).get("token").asText();
    }

    private JsonNode registerH5(String account, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("account", account, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res);
    }

    private JsonNode readData(MvcResult res) throws Exception {
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
    }
}
