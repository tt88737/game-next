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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PhaseBActivityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldSupportPhaseBGrowthActivitiesEndToEnd() throws Exception {
        String adminToken = loginAdmin();

        // 1. 验证 V14 菜单、按钮权限与预置种子数据
        MvcResult menusRes = mockMvc.perform(get("/api/v1/admin/auth/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String menusJson = readData(menusRes).toString();
        Assertions.assertTrue(menusJson.contains("/activity/gift-codes"));
        Assertions.assertTrue(menusJson.contains("/activity/tasks"));

        MvcResult treeRes = mockMvc.perform(get("/api/v1/admin/system/menus/tree")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String treeJson = readData(treeRes).toString();
        Assertions.assertTrue(treeJson.contains("activity:gift:save"));
        Assertions.assertTrue(treeJson.contains("activity:task:save"));

        MvcResult roleMenusRes = mockMvc.perform(get("/api/v1/admin/system/roles/1/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String roleMenusJson = readData(roleMenusRes).toString();
        Assertions.assertTrue(roleMenusJson.contains("44"));
        Assertions.assertTrue(roleMenusJson.contains("45"));
        Assertions.assertTrue(roleMenusJson.contains("130"));
        Assertions.assertTrue(roleMenusJson.contains("131"));

        mockMvc.perform(get("/api/v1/admin/activity/gift-codes")
                        .param("code", "GAMENEXT88")
                        .param("batchNo", "BATCH_INIT")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records[0].code").value("GAMENEXT88"));

        MvcResult tasksAdminRes = mockMvc.perform(get("/api/v1/admin/activity/tasks")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode adminTasks = readData(tasksAdminRes);
        Assertions.assertTrue(adminTasks.size() >= 3);
        Long firstTaskId = adminTasks.get(0).get("id").asLong();
        mockMvc.perform(put("/api/v1/admin/activity/tasks/" + firstTaskId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "taskCode", adminTasks.get(0).get("taskCode").asText(),
                                "taskType", adminTasks.get(0).get("taskType").asText(),
                                "title", adminTasks.get(0).get("title").asText(),
                                "targetBet", adminTasks.get(0).get("targetBet").asDouble(),
                                "rewardAmount", adminTasks.get(0).get("rewardAmount").asDouble(),
                                "sortOrder", adminTasks.get(0).get("sortOrder").asInt(),
                                "status", adminTasks.get(0).get("status").asInt()
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult reliefAdminRes = mockMvc.perform(get("/api/v1/admin/activity/relief-configs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode adminReliefs = readData(reliefAdminRes);
        Assertions.assertTrue(adminReliefs.size() >= 3);
        Long firstReliefId = adminReliefs.get(0).get("id").asLong();
        mockMvc.perform(put("/api/v1/admin/activity/relief-configs/" + firstReliefId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "minLossAmount", adminReliefs.get(0).get("minLossAmount").asDouble(),
                                "rewardAmount", adminReliefs.get(0).get("rewardAmount").asDouble(),
                                "sortOrder", adminReliefs.get(0).get("sortOrder").asInt(),
                                "status", adminReliefs.get(0).get("status").asInt()
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 2. 注册测试会员
        long suffix = System.currentTimeMillis() % 1000000;
        JsonNode regData = register("phaseb" + suffix, "Pass@1234", "PhaseB测试员");
        String h5Token = regData.get("token").asText();
        Long userId = regData.get("userId").asLong();

        // 3. 口令红包：后台创建 -> 停用拦截 -> 启用核销 -> 防重领
        String customCode = "PB" + suffix;
        MvcResult createCodeRes = mockMvc.perform(post("/api/v1/admin/activity/gift-codes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", customCode,
                                "title", "PhaseB专属红包",
                                "rewardAmount", 28.00,
                                "totalCount", 2,
                                "expireTime", "2099-12-31T23:59:59",
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long codeId = readData(createCodeRes).get(0).get("id").asLong();

        // 停用后无法核销
        mockMvc.perform(post("/api/v1/admin/activity/gift-codes/" + codeId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/h5/activity/gift-codes/redeem")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", customCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        // 启用后核销成功 + 重复核销防重
        mockMvc.perform(post("/api/v1/admin/activity/gift-codes/" + codeId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/h5/activity/gift-codes/redeem")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", customCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.rewardAmount").value(28.0));

        mockMvc.perform(post("/api/v1/h5/activity/gift-codes/redeem")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", customCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40900));

        Integer remaining = jdbcTemplate.queryForObject(
                "SELECT remaining_count FROM act_gift_code WHERE id = ?", Integer.class, codeId);
        Assertions.assertEquals(1, remaining);

        // 4. 邀请裂变转盘：初始 1 次机会 + 绑定下级增加次数 -> 攒满 100 一键领奖并开启第 2 轮
        mockMvc.perform(get("/api/v1/h5/activity/pdd-wheel/info")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.roundNo").value(1))
                .andExpect(jsonPath("$.data.spinsLeft").value(1));

        // 模拟邀请 6 位有效直属下级确保可攒满 100
        for (int i = 0; i < 6; i++) {
            JsonNode sub = register("pbsub" + suffix + "_" + i, "Pass@1234", "下级" + i);
            jdbcTemplate.update("UPDATE member_user SET parent_id = ? WHERE id = ?", userId, sub.get("userId").asLong());
        }

        int wheelStatus = 0;
        for (int i = 0; i < 7; i++) {
            MvcResult spinRes = mockMvc.perform(post("/api/v1/h5/activity/pdd-wheel/spin")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            JsonNode spinData = readData(spinRes);
            Assertions.assertTrue(spinData.get("spinAmount").asDouble() > 0);
            wheelStatus = spinData.get("status").asInt();
            if (wheelStatus == 1) {
                break;
            }
        }
        Assertions.assertEquals(1, wheelStatus);

        mockMvc.perform(post("/api/v1/h5/activity/pdd-wheel/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.rewardAmount").value(100.0))
                .andExpect(jsonPath("$.data.nextRoundNo").value(2));

        // 5. 每日/每周任务中心：造今日有效投注 600 -> 领取 DAILY_BET_500 -> 防重领
        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
        jdbcTemplate.update("""
                        INSERT INTO game_lottery_bet
                        (order_no, user_id, game_kind, room_code, issue_no, play_code, bet_content,
                         bet_amount, fee_amount, real_bet_amount, odds, win_amount, status, create_time, settle_time)
                        VALUES (?, ?, 'WINGO', '101', '20261222001', 'BIG_SMALL', 'BIG',
                                600.0000, 0.0000, 600.0000, 1.9800, 0.0000, 2, ?, ?)
                        """,
                "PBBET_TODAY_" + suffix, userId, nowUtc, nowUtc);

        MvcResult h5TasksRes = mockMvc.perform(get("/api/v1/h5/activity/tasks")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long daily500Id = null;
        for (JsonNode item : readData(h5TasksRes)) {
            if ("DAILY_BET_500".equals(item.get("taskCode").asText())) {
                daily500Id = item.get("id").asLong();
                Assertions.assertTrue(item.get("currentBet").asDouble() >= 600.0);
                Assertions.assertFalse(item.get("claimed").asBoolean());
            }
        }
        Assertions.assertNotNull(daily500Id);

        mockMvc.perform(post("/api/v1/h5/activity/tasks/" + daily500Id + "/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.rewardAmount").value(8.0));

        mockMvc.perform(post("/api/v1/h5/activity/tasks/" + daily500Id + "/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40900));

        // 6. 亏损救济金：造昨日投注 1000 派奖 200（净亏损 800）-> 匹配 500 档 18 元 -> 领取与防重领
        LocalDateTime yesterdayTime = LocalDate.now(ZoneOffset.UTC).minusDays(1).atTime(12, 0);
        jdbcTemplate.update("""
                        INSERT INTO game_lottery_bet
                        (order_no, user_id, game_kind, room_code, issue_no, play_code, bet_content,
                         bet_amount, fee_amount, real_bet_amount, odds, win_amount, status, create_time, settle_time)
                        VALUES (?, ?, 'WINGO', '101', '20261221001', 'BIG_SMALL', 'SMALL',
                                1000.0000, 0.0000, 1000.0000, 1.9800, 200.0000, 1, ?, ?)
                        """,
                "PBBET_YEST_" + suffix, userId, yesterdayTime, yesterdayTime);

        mockMvc.perform(get("/api/v1/h5/activity/relief/info")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.yesterdayLoss").value(800.0))
                .andExpect(jsonPath("$.data.eligible").value(true))
                .andExpect(jsonPath("$.data.claimed").value(false))
                .andExpect(jsonPath("$.data.rewardAmount").value(18.0));

        mockMvc.perform(post("/api/v1/h5/activity/relief/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.rewardAmount").value(18.0));

        mockMvc.perform(post("/api/v1/h5/activity/relief/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40900));

        // 校验钱包总入账金额：28 + 100 + 8 + 18 = 154
        BigDecimal balance = jdbcTemplate.queryForObject(
                "SELECT balance FROM finance_wallet WHERE user_id = ?", BigDecimal.class, userId);
        Assertions.assertNotNull(balance);
        Assertions.assertEquals(0, new BigDecimal("154.0000").compareTo(balance));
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
