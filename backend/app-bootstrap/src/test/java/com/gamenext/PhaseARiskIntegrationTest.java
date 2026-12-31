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
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PhaseARiskIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldSupportWinRateControlTurnoverFeeAndMultiAccountWithdraw() throws Exception {
        String adminToken = loginAdmin();
        Long wingoWinRateId = null;

        try {
            // 1. 验证 V13 菜单、权限与表预置数据
            MvcResult menusRes = mockMvc.perform(get("/api/v1/admin/auth/menus")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            Assertions.assertTrue(readData(menusRes).toString().contains("/game/win-rate"));

            MvcResult treeRes = mockMvc.perform(get("/api/v1/admin/system/menus/tree")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            Assertions.assertTrue(readData(treeRes).toString().contains("game:winrate:save"));

            MvcResult roleMenusRes = mockMvc.perform(get("/api/v1/admin/system/roles/1/menus")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            String roleMenusJson = readData(roleMenusRes).toString();
            Assertions.assertTrue(roleMenusJson.contains("43"));
            Assertions.assertTrue(roleMenusJson.contains("129"));

            MvcResult winRatesRes = mockMvc.perform(get("/api/v1/admin/game/win-rates")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.length()").value(5))
                    .andReturn();
            JsonNode winRates = readData(winRatesRes);
            for (JsonNode item : winRates) {
                if ("WINGO".equals(item.get("gameKind").asText())) {
                    wingoWinRateId = item.get("id").asLong();
                    Assertions.assertEquals("RANDOM", item.get("controlMode").asText());
                }
            }
            Assertions.assertNotNull(wingoWinRateId);

            // 2. 验证 H5 公开配置包含 withdrawFeeRate
            mockMvc.perform(get("/api/v1/h5/public/config"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.withdrawFeeRate").value(0));

            // 3. 注册测试会员并充值/调账
            String account = "phasea" + System.currentTimeMillis() % 100000;
            JsonNode regData = register(account, "Pass@1234", "PhaseA测试员");
            String h5Token = regData.get("token").asText();
            Long userId = regData.get("userId").asLong();

            mockMvc.perform(post("/api/v1/admin/finance/manual-adjust")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "userId", userId,
                                    "adjustType", "ADD",
                                    "amount", 5000,
                                    "remark", "PhaseA控盘测试资金"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            // 4. 开启 WINGO KILL_PROFIT 自动控盘，验证选择最小赔付号码
            mockMvc.perform(put("/api/v1/admin/game/win-rates/" + wingoWinRateId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "controlMode", "KILL_PROFIT",
                                    "targetKillRate", 0.05,
                                    "minPoolBet", 100,
                                    "status", 1
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            MvcResult currentRes = mockMvc.perform(get("/api/v1/h5/game/lottery/current")
                            .param("roomCode", "101")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            JsonNode currentIssue = readData(currentRes);
            Long issueId1 = currentIssue.get("issueId").asLong();
            String issueNo1 = currentIssue.get("issueNo").asText();

            // 封住 5~9 (BIG) 与 0,1,2,3，仅留 4 为 0 赔付
            placeBet(h5Token, "101", issueNo1, "BIG_SMALL", "BIG", 1000);
            placeBet(h5Token, "101", issueNo1, "NUMBER", "0", 500);
            placeBet(h5Token, "101", issueNo1, "NUMBER", "1", 500);
            placeBet(h5Token, "101", issueNo1, "NUMBER", "2", 500);
            placeBet(h5Token, "101", issueNo1, "NUMBER", "3", 500);

            mockMvc.perform(post("/api/v1/admin/game/lottery/issues/" + issueId1 + "/draw-now")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            String drawResult1 = jdbcTemplate.queryForObject(
                    "SELECT draw_result FROM game_lottery_issue WHERE id = ?", String.class, issueId1);
            Assertions.assertEquals("4", drawResult1);

            // 5. 验证 presetResult 优先级高于自动控盘
            MvcResult nextRes = mockMvc.perform(get("/api/v1/h5/game/lottery/current")
                            .param("roomCode", "101")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            JsonNode nextIssue = readData(nextRes);
            Long issueId2 = nextIssue.get("issueId").asLong();
            String issueNo2 = nextIssue.get("issueNo").asText();

            placeBet(h5Token, "101", issueNo2, "BIG_SMALL", "BIG", 500);

            mockMvc.perform(post("/api/v1/admin/game/lottery/issues/" + issueId2 + "/preset")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("presetResult", "9"))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            mockMvc.perform(post("/api/v1/admin/game/lottery/issues/" + issueId2 + "/draw-now")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            String drawResult2 = jdbcTemplate.queryForObject(
                    "SELECT draw_result FROM game_lottery_issue WHERE id = ?", String.class, issueId2);
            Assertions.assertEquals("9", drawResult2);

            // 6. 验证充值打码倍数 + 后台打码清零
            jdbcTemplate.update("UPDATE sys_config SET config_value = '2' WHERE config_key = 'recharge_turnover_multiplier'");
            MvcResult rcgRes = mockMvc.perform(post("/api/v1/h5/finance/recharge")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "amount", 200,
                                    "channelName", "USDT-TRC20",
                                    "remark", "测试打码倍数"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            Long rechargeId = readData(rcgRes).get("id").asLong();

            mockMvc.perform(post("/api/v1/admin/finance/recharge/" + rechargeId + "/approve")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            BigDecimal turnoverAfterRecharge = jdbcTemplate.queryForObject(
                    "SELECT required_turnover FROM finance_wallet WHERE user_id = ?", BigDecimal.class, userId);
            Assertions.assertEquals(0, new BigDecimal("400.0000").compareTo(turnoverAfterRecharge));

            // 后台 SET / ADD / CLEAR 打码量
            mockMvc.perform(post("/api/v1/admin/finance/turnover/adjust")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "userId", userId,
                                    "mode", "SET",
                                    "amount", 100,
                                    "remark", "设为100"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            mockMvc.perform(post("/api/v1/admin/finance/turnover/adjust")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "userId", userId,
                                    "mode", "ADD",
                                    "amount", -40,
                                    "remark", "扣减40"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            BigDecimal turnoverAfterAdd = jdbcTemplate.queryForObject(
                    "SELECT required_turnover FROM finance_wallet WHERE user_id = ?", BigDecimal.class, userId);
            Assertions.assertEquals(0, new BigDecimal("60.0000").compareTo(turnoverAfterAdd));

            mockMvc.perform(post("/api/v1/admin/finance/turnover/adjust")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "userId", userId,
                                    "mode", "CLEAR",
                                    "amount", 0,
                                    "remark", "清零打码"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            BigDecimal turnoverAfterClear = jdbcTemplate.queryForObject(
                    "SELECT required_turnover FROM finance_wallet WHERE user_id = ?", BigDecimal.class, userId);
            Assertions.assertEquals(0, BigDecimal.ZERO.compareTo(turnoverAfterClear));

            // 7. 验证多类型收款账户绑卡 + 提现手续费计算
            MvcResult cardRes = mockMvc.perform(post("/api/v1/h5/finance/bank-cards")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "accountType", "USDT",
                                    "network", "TRC20",
                                    "bankName", "USDT",
                                    "accountName", "PhaseA User",
                                    "cardNo", "T9yD14Nj9j7xAB4dbGeiX9h8unkKHxuWwb",
                                    "ifscCode", "",
                                    "isDefault", 1
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            Long cardId = readData(cardRes).asLong();

            mockMvc.perform(get("/api/v1/h5/finance/bank-cards")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[0].accountType").value("USDT"))
                    .andExpect(jsonPath("$.data[0].network").value("TRC20"));

            jdbcTemplate.update("UPDATE sys_config SET config_value = '0.05' WHERE config_key = 'withdraw_fee_rate'");
            mockMvc.perform(get("/api/v1/h5/public/config"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.withdrawFeeRate").value(0.05));

            MvcResult withdrawRes = mockMvc.perform(post("/api/v1/h5/finance/withdraw")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "bankCardId", cardId,
                                    "amount", 200,
                                    "remark", "USDT提现"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.feeAmount").value(10.0))
                    .andExpect(jsonPath("$.data.actualAmount").value(190.0))
                    .andReturn();
            String snapshotJson = readData(withdrawRes).get("bankSnapshotJson").asText();
            Assertions.assertTrue(snapshotJson.contains("USDT"));
            Assertions.assertTrue(snapshotJson.contains("TRC20"));
        } finally {
            if (wingoWinRateId != null) {
                jdbcTemplate.update(
                        "UPDATE game_lottery_win_rate_config SET control_mode = 'RANDOM', target_kill_rate = 0.0500, min_pool_bet = 100.00, status = 1 WHERE id = ?",
                        wingoWinRateId);
            }
            jdbcTemplate.update("UPDATE sys_config SET config_value = '1' WHERE config_key = 'recharge_turnover_multiplier'");
            jdbcTemplate.update("UPDATE sys_config SET config_value = '0' WHERE config_key = 'withdraw_fee_rate'");
        }
    }

    private void placeBet(String h5Token, String roomCode, String issueNo,
                          String playCode, String betContent, int amount) throws Exception {
        mockMvc.perform(post("/api/v1/h5/game/lottery/bet")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roomCode", roomCode,
                                "issueNo", issueNo,
                                "playCode", playCode,
                                "betContent", betContent,
                                "betAmount", amount
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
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

    private JsonNode register(String account, String password, String nickname) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "password", password,
                                "nickname", nickname
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res);
    }

    private JsonNode readData(MvcResult res) throws Exception {
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
    }
}
