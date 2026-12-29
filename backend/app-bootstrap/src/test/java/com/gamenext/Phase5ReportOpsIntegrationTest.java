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
import java.time.ZoneOffset;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase5ReportOpsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldPassPhase5ReportAndOpsClosedLoop() throws Exception {
        String adminToken = loginAdmin();

        // ========== 1. 准备会员、代理关系、充值与游戏数据 ==========
        JsonNode agentReg = registerH5("agent5", null);
        String agentToken = agentReg.get("token").asText();
        String agentInviteCode = mockMvc.perform(get("/api/v1/h5/growth/promotion/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + agentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();
        String inviteCode = objectMapper.readTree(agentInviteCode).get("data").get("inviteCode").asText();

        JsonNode playerReg = registerH5("player6460", inviteCode);
        String playerToken = playerReg.get("token").asText();
        Long playerId = playerReg.get("userId").asLong();

        JsonNode otherReg = registerH5("playerOther5", null);
        String otherToken = otherReg.get("token").asText();

        // player6460 充值 500 并审核通过
        MvcResult rechargeRes = mockMvc.perform(post("/api/v1/h5/finance/recharge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + playerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", "500.00",
                                "channelName", "UPI-FAST",
                                "remark", "Phase5测试充值"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long rechargeId = readData(rechargeRes).get("id").asLong();

        mockMvc.perform(post("/api/v1/admin/finance/recharge/" + rechargeId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"Phase5测试入账\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // player6460 玩一局三方模拟游戏（下注 100.00），触发投注/派彩与代理返佣
        jdbcTemplate.update("UPDATE sys_config SET config_value = '0' WHERE config_key = 'rebate_anti_self_brush'");
        try {
            mockMvc.perform(post("/api/v1/h5/game/third/sim-round")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + playerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "gameCode", "FORTUNE_OX",
                                    "betAmount", "100.00",
                                    "roundOrderNo", "P5-ROUND-" + System.currentTimeMillis()
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));
        } finally {
            jdbcTemplate.update("UPDATE sys_config SET config_value = '1' WHERE config_key = 'rebate_anti_self_brush'");
        }

        // ========== 2. 运营报表（R1, R4）：仪表盘、日报、代理业绩、90 天超限拦截 ==========
        MvcResult dashRes = mockMvc.perform(get("/api/v1/admin/report/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode dash = readData(dashRes);
        Assertions.assertTrue(dash.get("todayRegisterCount").asLong() >= 3);
        Assertions.assertTrue(new BigDecimal(dash.get("todayRechargeAmount").asText()).compareTo(new BigDecimal("500.00")) >= 0);
        Assertions.assertTrue(new BigDecimal(dash.get("todayValidBet").asText()).compareTo(new BigDecimal("100.00")) >= 0);
        Assertions.assertTrue(new BigDecimal(dash.get("totalValidBet").asText()).compareTo(new BigDecimal("100.00")) >= 0);

        String todayStr = LocalDate.now(ZoneOffset.UTC).toString();
        MvcResult dailyRes = mockMvc.perform(get("/api/v1/admin/report/daily")
                        .param("startDate", todayStr)
                        .param("endDate", todayStr)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andReturn();
        JsonNode todayRow = readData(dailyRes).get(0);
        Assertions.assertEquals(todayStr, todayRow.get("statDate").asText());
        Assertions.assertTrue(new BigDecimal(todayRow.get("rechargeAmount").asText()).compareTo(new BigDecimal("500.00")) >= 0);

        // 超过 90 天拦截
        mockMvc.perform(get("/api/v1/admin/report/daily")
                        .param("startDate", "2026-01-01")
                        .param("endDate", "2026-05-01")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40001));

        // 代理业绩报表：agent5 下级数 >= 1，团队投注 >= 100，返佣 > 0
        MvcResult agentRepRes = mockMvc.perform(get("/api/v1/admin/report/agent")
                        .param("account", "agent5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andReturn();
        JsonNode agentRow = readData(agentRepRes).get("records").get(0);
        Assertions.assertEquals("agent5", agentRow.get("account").asText());
        Assertions.assertTrue(agentRow.get("subCount").asLong() >= 1);
        Assertions.assertTrue(new BigDecimal(agentRow.get("teamValidBet").asText()).compareTo(new BigDecimal("100.00")) >= 0);
        Assertions.assertTrue(new BigDecimal(agentRow.get("totalEarnedRebate").asText()).compareTo(BigDecimal.ZERO) > 0);

        // ========== 3. 公告与站内信（R2） ==========
        // 匿名访问公开公告，可见预置公告
        mockMvc.perform(get("/api/v1/h5/ops/notices"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].title").value("平台全新升级公告"));

        // 后台新建公告并停用测试
        MvcResult noticeRes = mockMvc.perform(post("/api/v1/admin/ops/notices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "春节充值活动开启",
                                "content", "活动期间充值即享额外好礼",
                                "status", 1,
                                "sortOrder", 0
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long noticeId = readData(noticeRes).asLong();

        mockMvc.perform(get("/api/v1/h5/ops/notices"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].title").value("春节充值活动开启"));

        mockMvc.perform(get("/api/v1/admin/ops/notices")
                        .param("title", "春节")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1));

        mockMvc.perform(post("/api/v1/admin/ops/notices/" + noticeId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 后台向 player6460 发送个人站内信 + 全员群发站内信
        MvcResult msgRes = mockMvc.perform(post("/api/v1/admin/ops/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", "player6460",
                                "title", "VIP专属福利通知",
                                "content", "恭喜您获得专属礼金资格"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long personalMsgId = readData(msgRes).asLong();

        mockMvc.perform(post("/api/v1/admin/ops/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", 0,
                                "title", "全员系统维护通知",
                                "content", "本周日凌晨进行例行维护"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 后台按 title 筛选站内信
        mockMvc.perform(get("/api/v1/admin/ops/messages")
                        .param("title", "VIP")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1));

        // player6460 收件箱可见个人+全员共2条，并标个人消息为已读
        mockMvc.perform(get("/api/v1/h5/ops/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + playerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(2));

        mockMvc.perform(post("/api/v1/h5/ops/messages/" + personalMsgId + "/read")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + playerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 他人越权标已读被拦截
        mockMvc.perform(post("/api/v1/h5/ops/messages/" + personalMsgId + "/read")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40300));

        // ========== 4. 自助工单全链路与越权/重复回复拦截（R3, R4） ==========
        MvcResult woCreateRes = mockMvc.perform(post("/api/v1/h5/ops/work-orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + playerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "category", "RECHARGE",
                                "content", "请问充值多久到账？"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.status").value(0))
                .andReturn();
        Long workOrderId = readData(woCreateRes).get("id").asLong();
        Assertions.assertEquals(playerId, readData(woCreateRes).get("userId").asLong());

        // 后台按 account / orderNo 筛选工单
        String woOrderNo = readData(woCreateRes).get("orderNo").asText();
        mockMvc.perform(get("/api/v1/admin/ops/work-orders")
                        .param("account", "player6460")
                        .param("orderNo", woOrderNo)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1));

        // 后台回复工单
        mockMvc.perform(post("/api/v1/admin/ops/work-orders/" + workOrderId + "/reply")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"replyContent\":\"您的充值已到账，请查收\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 二次回复同一工单被拦截 (50001)
        mockMvc.perform(post("/api/v1/admin/ops/work-orders/" + workOrderId + "/reply")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"replyContent\":\"重复回复\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50001));

        // player6460 查看工单详情，可见回复内容
        mockMvc.perform(get("/api/v1/h5/ops/work-orders/" + workOrderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + playerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.replyContent").value("您的充值已到账，请查收"));

        // playerOther5 尝试越权读取工单被拦截 (40300)
        mockMvc.perform(get("/api/v1/h5/ops/work-orders/" + workOrderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40300));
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

    private JsonNode registerH5(String account, String inviteCode) throws Exception {
        Map<String, Object> body = inviteCode == null
                ? Map.of("account", account, "password", "Player@123", "nickname", account)
                : Map.of("account", account, "password", "Player@123", "nickname", account, "inviteCode", inviteCode);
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
