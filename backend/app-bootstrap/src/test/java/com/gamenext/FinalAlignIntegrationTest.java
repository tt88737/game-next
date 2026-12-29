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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FinalAlignIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldAlignBannerRiskAndTestAccountFilter() throws Exception {
        String adminToken = loginAdmin();

        // 1. 验证 V12 菜单与按钮权限
        MvcResult menusRes = mockMvc.perform(get("/api/v1/admin/auth/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String menusJson = readData(menusRes).toString();
        Assertions.assertTrue(menusJson.contains("/ops/banners"));

        MvcResult permsRes = mockMvc.perform(get("/api/v1/admin/system/menus/tree")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String permsJson = readData(permsRes).toString();
        Assertions.assertTrue(permsJson.contains("ops:banner:save"));
        Assertions.assertTrue(permsJson.contains("member:test:flag"));

        MvcResult roleMenusRes = mockMvc.perform(get("/api/v1/admin/system/roles/1/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String roleMenusJson = readData(roleMenusRes).toString();
        Assertions.assertTrue(roleMenusJson.contains("42"));
        Assertions.assertTrue(roleMenusJson.contains("127"));
        Assertions.assertTrue(roleMenusJson.contains("128"));

        // 2. 验证 H5 公开配置新增 serviceUrl 与 apkDownloadUrl
        mockMvc.perform(get("/api/v1/h5/public/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.serviceUrl").value("https://t.me/gamenext_support"))
                .andExpect(jsonPath("$.data.apkDownloadUrl").value("/download/game-next.apk"));

        // 3. 验证 Banner CRUD 与 H5 匿名查询
        mockMvc.perform(get("/api/v1/admin/ops/banners")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        mockMvc.perform(get("/api/v1/admin/ops/banners")
                        .param("title", "黑金")
                        .param("status", "1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        mockMvc.perform(get("/api/v1/admin/ops/banners")
                        .param("title", "不存在的Banner")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        MvcResult createBannerRes = mockMvc.perform(post("/api/v1/admin/ops/banners")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "测试活动Banner",
                                "imageUrl", "/assets/banners/test-banner.png",
                                "linkUrl", "/activity",
                                "sortOrder", 0,
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long bannerId = readData(createBannerRes).asLong();

        // H5 匿名查询应返回 3 条启用 Banner，且 sortOrder=0 的排第一
        mockMvc.perform(get("/api/v1/h5/ops/banners"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].title").value("测试活动Banner"));

        // 停用该 Banner 后，H5 仅返回 2 条
        mockMvc.perform(put("/api/v1/admin/ops/banners/" + bannerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "测试活动Banner-停用",
                                "imageUrl", "/assets/banners/test-banner.png",
                                "linkUrl", "/activity",
                                "sortOrder", 0,
                                "status", 0
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/h5/ops/banners"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        mockMvc.perform(delete("/api/v1/admin/ops/banners/" + bannerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 4. 验证彩票单期累计限红防拆单
        MvcResult playsRes = mockMvc.perform(get("/api/v1/admin/game/lottery/plays")
                        .param("gameKind", "WINGO")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        Long bigSmallPlayId = null;
        for (JsonNode p : readData(playsRes)) {
            if ("BIG_SMALL".equals(p.get("playCode").asText())) {
                bigSmallPlayId = p.get("id").asLong();
                break;
            }
        }
        Assertions.assertNotNull(bigSmallPlayId);

        // periodMaxBet < maxBet 应被拦截
        mockMvc.perform(put("/api/v1/admin/game/lottery/plays/" + bigSmallPlayId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "playName", "大小",
                                "odds", "2.0000",
                                "minBet", "1.00",
                                "maxBet", "100.00",
                                "periodMaxBet", "80.00",
                                "status", 1,
                                "sortOrder", 2
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40001));

        // 设置单注上限 100.00，单期累计限红 150.00
        mockMvc.perform(put("/api/v1/admin/game/lottery/plays/" + bigSmallPlayId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "playName", "大小",
                                "odds", "2.0000",
                                "minBet", "1.00",
                                "maxBet", "100.00",
                                "periodMaxBet", "150.00",
                                "status", 1,
                                "sortOrder", 2
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 注册测试玩家并加款 500
        JsonNode playerData = register("finaltest01", "Player@123", "测试账号01");
        String h5Token = playerData.get("token").asText();
        Long testUserId = playerData.get("userId").asLong();

        mockMvc.perform(post("/api/v1/admin/finance/manual-adjust")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", testUserId,
                                "adjustType", "ADD",
                                "amount", "500.00",
                                "remark", "终极对齐测试加款"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult currentIssueRes = mockMvc.perform(get("/api/v1/h5/game/lottery/current")
                        .param("roomCode", "104")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andReturn();
        String issueNo = readData(currentIssueRes).get("issueNo").asText();

        // 第一注 100.00 应成功
        mockMvc.perform(post("/api/v1/h5/game/lottery/bet")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roomCode", "104",
                                "issueNo", issueNo,
                                "playCode", "BIG_SMALL",
                                "betContent", "BIG",
                                "betAmount", "100.00"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 第二注 60.00（单注未超 100，但累计 160 > 150）应被单期累计限红拦截
        mockMvc.perform(post("/api/v1/h5/game/lottery/bet")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roomCode", "104",
                                "issueNo", issueNo,
                                "playCode", "BIG_SMALL",
                                "betContent", "SMALL",
                                "betAmount", "60.00"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        // 验证超限拦截回滚了扣款事务：钱包余额应仍为 400.00（500 - 100）
        BigDecimal balanceAfterReject = jdbcTemplate.queryForObject(
                "SELECT balance FROM finance_wallet WHERE user_id = ?", BigDecimal.class, testUserId);
        Assertions.assertEquals(0, new BigDecimal("400.00").compareTo(balanceAfterReject));

        // 恢复默认限红
        mockMvc.perform(put("/api/v1/admin/game/lottery/plays/" + bigSmallPlayId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "playName", "大小",
                                "odds", "2.0000",
                                "minBet", "1.00",
                                "maxBet", "100000.00",
                                "periodMaxBet", "200000.00",
                                "status", 1,
                                "sortOrder", 2
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 5. 验证测试账号标记与报表 excludeTest=true 过滤
        // 测试账号提交一笔充值并由管理员审核通过
        MvcResult rechargeRes = mockMvc.perform(post("/api/v1/h5/finance/recharge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", "200.00",
                                "channelName", "BANK_TRANSFER"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long rechargeId = readData(rechargeRes).get("id").asLong();

        mockMvc.perform(post("/api/v1/admin/finance/recharge/" + rechargeId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "remark", "测试号充值确认"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 切换为测试账号 isTest=1
        mockMvc.perform(post("/api/v1/admin/member/users/" + testUserId + "/test-flag")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("isTest", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 会员列表按 isTest=1 筛选
        mockMvc.perform(get("/api/v1/admin/member/page")
                        .param("account", "finaltest01")
                        .param("isTest", "1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].isTest").value(1));

        // 对比当日报表 excludeTest=false 与 excludeTest=true
        String today = LocalDate.now(ZoneOffset.UTC).toString();
        MvcResult allDailyRes = mockMvc.perform(get("/api/v1/admin/report/daily")
                        .param("startDate", today)
                        .param("endDate", today)
                        .param("excludeTest", "false")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode allDay = readData(allDailyRes).get(0);

        MvcResult pureDailyRes = mockMvc.perform(get("/api/v1/admin/report/daily")
                        .param("startDate", today)
                        .param("endDate", today)
                        .param("excludeTest", "true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode pureDay = readData(pureDailyRes).get(0);

        Assertions.assertTrue(allDay.get("registerCount").asLong() > pureDay.get("registerCount").asLong());
        BigDecimal rechargeDiff = allDay.get("rechargeAmount").decimalValue()
                .subtract(pureDay.get("rechargeAmount").decimalValue());
        Assertions.assertTrue(rechargeDiff.compareTo(new BigDecimal("200.00")) >= 0);

        // 清理测试账号产生的业务数据，避免污染共享内存库中其他集成测试
        jdbcTemplate.update("DELETE FROM finance_wallet_ledger WHERE user_id = ?", testUserId);
        jdbcTemplate.update("DELETE FROM finance_recharge_order WHERE user_id = ?", testUserId);
        jdbcTemplate.update("DELETE FROM game_lottery_bet WHERE user_id = ?", testUserId);
        jdbcTemplate.update("DELETE FROM finance_wallet WHERE user_id = ?", testUserId);
        jdbcTemplate.update("DELETE FROM member_user WHERE id = ?", testUserId);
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
