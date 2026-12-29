package com.gamenext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.activity.service.ActivityEventListener;
import com.gamenext.common.event.BetSettledEvent;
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
import java.time.LocalDate;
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
class Spec31Batch2IntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ActivityEventListener activityEventListener;

    @Test
    void shouldVerifySpec31Marketing1to1AndGrowthRecords() throws Exception {
        // 1. 校验 V28 数据表、sys_config、sys_menu 与角色授权
        Integer invTierCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM act_invitation_tier", Integer.class);
        Assertions.assertTrue(invTierCount != null && invTierCount >= 3);

        Integer redepTierCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM act_redeposit_tier", Integer.class);
        Assertions.assertTrue(redepTierCount != null && redepTierCount >= 2);

        Integer cfgCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_config WHERE config_key IN " +
                        "('piggy_bank_rate','piggy_bank_min_claim','daily_rank_top1_bonus','daily_rank_top2_bonus','daily_rank_top3_bonus')",
                Integer.class);
        Assertions.assertEquals(5, cfgCount);

        Integer menuCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_menu WHERE id IN (71, 147)", Integer.class);
        Assertions.assertEquals(2, menuCount);

        Integer roleMenuCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_role_menu WHERE role_id = 1 AND menu_id IN (71, 147)", Integer.class);
        Assertions.assertEquals(2, roleMenuCount);

        String adminToken = loginAdmin("admin", "Admin@123");
        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);

        // 注册主测试用户与直属下级
        JsonNode parentReg = registerH5("spec31p" + suffix, "Pass@123456");
        Long parentId = parentReg.get("userId").asLong();
        String parentToken = parentReg.get("token").asText();

        String parentInviteCode = jdbcTemplate.queryForObject(
                "SELECT invite_code FROM member_user WHERE id = ?", String.class, parentId);
        MvcResult subRegRes = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", "spec31s" + suffix,
                                "password", "Pass@123456",
                                "inviteCode", parentInviteCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long subId = readData(subRegRes).get("userId").asLong();

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        // 2. 邀请阶梯奖：给下级写入一笔 200 元已审充值，领取第 1 档并校验防重领
        jdbcTemplate.update(
                "INSERT INTO finance_recharge_order (order_no, user_id, amount, channel_name, status, audit_time, create_time) " +
                        "VALUES (?, ?, 200.0000, 'BANK', 1, ?, ?)",
                "RCHINV" + suffix, subId, Timestamp.valueOf(now), Timestamp.valueOf(now));

        mockMvc.perform(get("/api/v1/h5/activity/invitation-bonus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.qualifiedCount").value(1))
                .andExpect(jsonPath("$.data.tiers[0].eligible").value(true));

        mockMvc.perform(post("/api/v1/h5/activity/invitation-bonus/1/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.rewardAmount").value(18.0));

        // 重复领取拦截
        mockMvc.perform(post("/api/v1/h5/activity/invitation-bonus/1/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        // 3. 每日流水榜：插入昨日大额注单使 parentId 成为昨日 Top 1，领取昨日宝箱并校验防重领
        LocalDateTime yesterdayNoon = LocalDate.now(ZoneOffset.UTC).minusDays(1).atTime(12, 0);
        jdbcTemplate.update(
                "INSERT INTO game_lottery_bet (order_no, user_id, game_kind, room_code, issue_no, play_code, bet_content, " +
                        "bet_amount, fee_amount, real_bet_amount, odds, win_amount, status, create_time, settle_time) " +
                        "VALUES (?, ?, 'CANADA28', 'LOW', '20261224001', 'BIG', 'BIG', 999999.0000, 0.0000, 999999.0000, 1.98, 0.0000, 2, ?, ?)",
                "BETRNK" + suffix, parentId, Timestamp.valueOf(yesterdayNoon), Timestamp.valueOf(yesterdayNoon));

        mockMvc.perform(get("/api/v1/h5/activity/daily-rank")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.myYesterdayRank").value(1))
                .andExpect(jsonPath("$.data.canClaimYesterday").value(true));

        mockMvc.perform(post("/api/v1/h5/activity/daily-rank/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.rank").value(1))
                .andExpect(jsonPath("$.data.rewardAmount").value(188.0));

        mockMvc.perform(post("/api/v1/h5/activity/daily-rank/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        // 4. 存钱罐：触发 BetSettledEvent 自动蓄水 4000 * 0.005 = 20.00 (>= 10.00) 并提取
        activityEventListener.onBetSettled(new BetSettledEvent(
                "BETPIG" + suffix,
                parentId,
                "CANADA28",
                new BigDecimal("4000.0000")
        ));

        mockMvc.perform(get("/api/v1/h5/activity/piggy-bank")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.savedAmount").value(20.0))
                .andExpect(jsonPath("$.data.canClaim").value(true));

        mockMvc.perform(post("/api/v1/h5/activity/piggy-bank/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.claimedAmount").value(20.0));

        mockMvc.perform(get("/api/v1/h5/activity/piggy-bank")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.savedAmount").value(0.0))
                .andExpect(jsonPath("$.data.canClaim").value(false));

        // 5. 日常复充返利：写入今日 600 元已审充值，领取第 1 档 (满500->15) 并校验防重领
        jdbcTemplate.update(
                "INSERT INTO finance_recharge_order (order_no, user_id, amount, channel_name, status, audit_time, create_time) " +
                        "VALUES (?, ?, 600.0000, 'BANK', 1, ?, ?)",
                "RCHRDP" + suffix, parentId, Timestamp.valueOf(now), Timestamp.valueOf(now));

        mockMvc.perform(get("/api/v1/h5/activity/redeposit-bonus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.todayRecharge").value(600.0))
                .andExpect(jsonPath("$.data.tiers[0].eligible").value(true));

        mockMvc.perform(post("/api/v1/h5/activity/redeposit-bonus/1/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.rewardAmount").value(15.0));

        mockMvc.perform(post("/api/v1/h5/activity/redeposit-bonus/1/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        // 6. H5 成长独立记录子列表
        mockMvc.perform(get("/api/v1/h5/growth/vip/records")
                        .param("page", "1").param("size", "10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records").isArray());

        mockMvc.perform(get("/api/v1/h5/growth/wash/records")
                        .param("page", "1").param("size", "10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records").isArray());

        mockMvc.perform(get("/api/v1/h5/growth/rebate/records")
                        .param("page", "1").param("size", "10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records").isArray());

        // 7. 后台营销阶梯配置增删改查
        MvcResult createInvRes = mockMvc.perform(post("/api/v1/admin/activity/invitation-tiers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "invitedCount", 50,
                                "minRechargeAmount", 200.00,
                                "rewardAmount", 888.00,
                                "status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long createdInvId = readData(createInvRes).get("id").asLong();

        mockMvc.perform(get("/api/v1/admin/activity/invitation-tiers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(delete("/api/v1/admin/activity/invitation-tiers/" + createdInvId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult createRedepRes = mockMvc.perform(post("/api/v1/admin/activity/redeposit-tiers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "periodType", "WEEKLY",
                                "minRechargeAmount", 10000.00,
                                "rewardAmount", 288.00,
                                "status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long createdRedepId = readData(createRedepRes).get("id").asLong();

        mockMvc.perform(get("/api/v1/admin/activity/redeposit-tiers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(delete("/api/v1/admin/activity/redeposit-tiers/" + createdRedepId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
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
