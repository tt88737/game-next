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
class PhaseCDIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldSupportPhaseCDAgentI18nAndSpecialBonusesEndToEnd() throws Exception {
        String adminToken = loginAdmin();
        String suffix = String.valueOf(System.currentTimeMillis() % 100000);

        // 1. 验证 V15 菜单与按钮权限
        MvcResult menusRes = mockMvc.perform(get("/api/v1/admin/auth/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String menusJson = readData(menusRes).toString();
        Assertions.assertTrue(menusJson.contains("/ops/posters"));
        Assertions.assertTrue(menusJson.contains("/system/area-codes"));

        MvcResult treeRes = mockMvc.perform(get("/api/v1/admin/system/menus/tree")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String treeJson = readData(treeRes).toString();
        Assertions.assertTrue(treeJson.contains("ops:poster:save"));
        Assertions.assertTrue(treeJson.contains("system:areacode:save"));

        // 2. R1 推广海报 CRUD 与 C 端查询
        MvcResult postersRes = mockMvc.perform(get("/api/v1/admin/ops/posters")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Assertions.assertTrue(readData(postersRes).size() >= 2);

        MvcResult createPosterRes = mockMvc.perform(post("/api/v1/admin/ops/posters")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "测试海报" + suffix,
                                "imageUrl", "/assets/posters/test.png",
                                "subtitle", "副标题",
                                "sortOrder", 99,
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long posterId = readData(createPosterRes).asLong();

        // 编辑海报（停用）
        mockMvc.perform(post("/api/v1/admin/ops/posters")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "id", posterId,
                                "title", "测试海报-停用" + suffix,
                                "imageUrl", "/assets/posters/test.png",
                                "subtitle", "副标题2",
                                "sortOrder", 99,
                                "status", 0
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 3. R1 代理团队详情（脱敏、分页、今日业绩）与 C 端海报展示
        JsonNode agentA = register("agentA" + suffix, "Pass@1234", "AgentA", null);
        String tokenA = agentA.get("token").asText();
        Long userAId = agentA.get("userId").asLong();

        MvcResult overviewRes = mockMvc.perform(get("/api/v1/h5/growth/promotion/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String inviteCodeA = readData(overviewRes).get("inviteCode").asText();

        JsonNode subB = register("pl" + suffix + "60", "Pass@1234", "SubB", inviteCodeA);
        String tokenB = subB.get("token").asText();
        Long userBId = subB.get("userId").asLong();

        MvcResult overviewBRes = mockMvc.perform(get("/api/v1/h5/growth/promotion/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn();
        String inviteCodeB = readData(overviewBRes).get("inviteCode").asText();

        JsonNode subC = register("pl" + suffix + "99", "Pass@1234", "SubC", inviteCodeB);
        Long userCId = subC.get("userId").asLong();

        // 为 B 造今日充值 200 与有效投注 500
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        jdbcTemplate.update("""
                        INSERT INTO finance_recharge_order
                        (order_no, user_id, channel_name, amount, status, audit_time, create_time)
                        VALUES (?, ?, 'USDT', 200.0000, 1, ?, ?)
                        """,
                "CDREC_" + suffix, userBId, now, now);

        jdbcTemplate.update("""
                        INSERT INTO game_lottery_bet
                        (order_no, user_id, game_kind, room_code, issue_no, play_code, bet_content,
                         bet_amount, fee_amount, real_bet_amount, odds, win_amount, status, create_time, settle_time)
                        VALUES (?, ?, 'WINGO', '101', '20261222001', 'BIG_SMALL', 'BIG',
                                500.0000, 0.0000, 500.0000, 1.9800, 0.0000, 2, ?, ?)
                        """,
                "CDBET_" + suffix, userBId, now, now);

        MvcResult subAllRes = mockMvc.perform(get("/api/v1/h5/growth/team/subordinates")
                        .param("page", "1")
                        .param("size", "10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.todayTeamDeposit").value(200.0))
                .andExpect(jsonPath("$.data.todayTeamBet").value(500.0))
                .andReturn();
        JsonNode subData = readData(subAllRes);
        String subRecordsJson = subData.get("records").toString();
        Assertions.assertTrue(subRecordsJson.contains("pl****60"));
        Assertions.assertTrue(subRecordsJson.contains("pl****99"));

        // 按 level=1 筛选仅返回 B
        mockMvc.perform(get("/api/v1/h5/growth/team/subordinates")
                        .param("level", "1")
                        .param("page", "1")
                        .param("size", "10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].memberId").value(userBId))
                .andExpect(jsonPath("$.data.records[0].usernameMasked").value("pl****60"))
                .andExpect(jsonPath("$.data.records[0].totalDeposit").value(200.0))
                .andExpect(jsonPath("$.data.records[0].totalBet").value(500.0));

        // C 端查询海报仅返回启用项
        MvcResult h5PostersRes = mockMvc.perform(get("/api/v1/h5/growth/posters")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String h5PostersJson = readData(h5PostersRes).toString();
        Assertions.assertFalse(h5PostersJson.contains("测试海报-停用" + suffix));

        // 删除测试海报
        mockMvc.perform(delete("/api/v1/admin/ops/posters/" + posterId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 4. R2 绑卡送礼防重领 & 老会员回归礼金
        mockMvc.perform(get("/api/v1/h5/activity/special-bonuses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.bindCard.hasBankCard").value(false))
                .andExpect(jsonPath("$.data.bindCard.eligible").value(false))
                .andExpect(jsonPath("$.data.bindCard.claimed").value(false))
                .andExpect(jsonPath("$.data.bindCard.amount").value(8.0))
                .andExpect(jsonPath("$.data.returnBonus.eligible").value(false))
                .andExpect(jsonPath("$.data.returnBonus.requiredInactiveDays").value(7));

        // 未绑卡领取失败
        mockMvc.perform(post("/api/v1/h5/activity/bind-card/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        // 绑定提现账户
        mockMvc.perform(post("/api/v1/h5/finance/bank-cards")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bankName", "ICBC",
                                "accountName", "Agent A",
                                "cardNo", "622202100111222333",
                                "accountType", "BANK",
                                "isDefault", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 首次领取绑卡礼金成功
        mockMvc.perform(post("/api/v1/h5/activity/bind-card/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.amount").value(8.0))
                .andExpect(jsonPath("$.data.balance").value(8.0));

        // 重复领取拒绝
        mockMvc.perform(post("/api/v1/h5/activity/bind-card/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50001));

        // 模拟老会员（注册时间 10 天前）
        jdbcTemplate.update("UPDATE member_user SET create_time = ? WHERE id = ?",
                now.minusDays(10), userAId);

        mockMvc.perform(get("/api/v1/h5/activity/special-bonuses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.bindCard.claimed").value(true))
                .andExpect(jsonPath("$.data.returnBonus.eligible").value(true));

        mockMvc.perform(post("/api/v1/h5/activity/return-bonus/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.amount").value(18.0))
                .andExpect(jsonPath("$.data.balance").value(26.0));

        mockMvc.perform(post("/api/v1/h5/activity/return-bonus/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50001));

        // 5. R3 区号配置 CRUD 与 /h5/public/config
        MvcResult areaListRes = mockMvc.perform(get("/api/v1/admin/system/area-codes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Assertions.assertTrue(readData(areaListRes).size() >= 5);

        String testDialCode = "+84" + (suffix.substring(0, 2));
        MvcResult saveAreaRes = mockMvc.perform(post("/api/v1/admin/system/area-codes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "countryName", "越南" + suffix,
                                "dialCode", testDialCode,
                                "langCode", "en-US",
                                "sortOrder", 10,
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long areaId = readData(saveAreaRes).asLong();

        MvcResult pubRes = mockMvc.perform(get("/api/v1/h5/public/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String pubJson = readData(pubRes).toString();
        Assertions.assertTrue(pubJson.contains("+86"));
        Assertions.assertTrue(pubJson.contains(testDialCode));

        // 停用后公开配置不再返回
        mockMvc.perform(post("/api/v1/admin/system/area-codes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "id", areaId,
                                "countryName", "越南" + suffix,
                                "dialCode", testDialCode,
                                "langCode", "en-US",
                                "sortOrder", 10,
                                "status", 0
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult pubRes2 = mockMvc.perform(get("/api/v1/h5/public/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Assertions.assertFalse(readData(pubRes2).toString().contains(testDialCode));

        // 删除测试区号
        mockMvc.perform(delete("/api/v1/admin/system/area-codes/" + areaId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 核对 A 最终余额 = 8 + 18 = 26
        BigDecimal balanceA = jdbcTemplate.queryForObject(
                "SELECT balance FROM finance_wallet WHERE user_id = ?", BigDecimal.class, userAId);
        Assertions.assertNotNull(balanceA);
        Assertions.assertEquals(0, new BigDecimal("26.0000").compareTo(balanceA));
        Assertions.assertNotNull(userCId);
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

    private JsonNode register(String account, String password, String nickname, String inviteCode) throws Exception {
        Map<String, Object> body = inviteCode == null
                ? Map.of("account", account, "password", password, "nickname", nickname)
                : Map.of("account", account, "password", password, "nickname", nickname, "inviteCode", inviteCode);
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
