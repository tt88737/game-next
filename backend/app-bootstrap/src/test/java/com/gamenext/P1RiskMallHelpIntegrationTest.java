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
class P1RiskMallHelpIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldCoverRiskControlBankCardUnbindMallJackpotAgentGiftCodeAndHelpFeedback() throws Exception {
        String adminToken = loginAdmin();
        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);

        // 0. 验证 V17 菜单与按钮权限
        MvcResult treeRes = mockMvc.perform(get("/api/v1/admin/system/menus/tree")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String treeStr = readData(treeRes).toString();
        Assertions.assertTrue(treeStr.contains("member:risk:list"));
        Assertions.assertTrue(treeStr.contains("member:risk:save"));
        Assertions.assertTrue(treeStr.contains("system:ipwhitelist:list"));
        Assertions.assertTrue(treeStr.contains("system:ipwhitelist:save"));
        Assertions.assertTrue(treeStr.contains("ops:help:list"));
        Assertions.assertTrue(treeStr.contains("ops:help:save"));

        // 1. 注册两个会员（B 使用 A 的邀请码）并充值
        String accA = "p1userA" + suffix;
        JsonNode regA = register(accA, "Pass@1234", "P1UserA", null);
        Long userAId = regA.get("userId").asLong();
        String inviteCodeA = regA.get("inviteCode").asText();

        String accB = "p1userB" + suffix;
        JsonNode regB = register(accB, "Pass@1234", "P1UserB", inviteCodeA);
        Long userBId = regB.get("userId").asLong();

        jdbcTemplate.update("UPDATE finance_wallet SET balance = balance + 500.0000 WHERE user_id IN (?, ?)", userAId, userBId);

        // 2. R1 同 IP 登录记录与排查
        String sharedIp = "203.0.113." + (10 + (int) (System.currentTimeMillis() % 200));
        String tokenA = loginH5WithIp(accA, "Pass@1234", sharedIp, "P1Agent/1.0");
        String tokenB = loginH5WithIp(accB, "Pass@1234", sharedIp, "P1Agent/2.0");

        MvcResult logRes = mockMvc.perform(get("/api/v1/admin/member/risk/login-logs")
                        .param("ip", sharedIp)
                        .param("page", "1")
                        .param("size", "15")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Assertions.assertTrue(readData(logRes).get("total").asLong() >= 2);

        MvcResult sameIpRes = mockMvc.perform(get("/api/v1/admin/member/risk/same-ip")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        boolean foundSharedIp = false;
        for (JsonNode item : readData(sameIpRes)) {
            if (sharedIp.equals(item.get("loginIp").asText())) {
                foundSharedIp = true;
                Assertions.assertTrue(item.get("accountCount").asInt() >= 2);
                Assertions.assertFalse(item.path("lastLoginTime").isNull());
            }
        }
        Assertions.assertTrue(foundSharedIp);

        // 3. R1 BETTING 黑名单拦截与解除
        MvcResult betBlRes = mockMvc.perform(post("/api/v1/admin/member/risk/blacklist")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", userAId,
                                "username", accA,
                                "blockType", "BETTING",
                                "reason", "测试投注风控"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long betBlacklistId = readData(betBlRes).asLong();

        MvcResult currentRes = mockMvc.perform(get("/api/v1/h5/game/lottery/current")
                        .param("roomCode", "501")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();
        String issueNo = readData(currentRes).get("issueNo").asText();

        // 黑名单内投注被拦截
        mockMvc.perform(post("/api/v1/h5/game/lottery/bet")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roomCode", "501",
                                "issueNo", issueNo,
                                "playCode", "SIDE",
                                "betContent", "DRAGON",
                                "betAmount", new BigDecimal("10")
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40300));

        // 解除 BETTING 黑名单后恢复投注
        mockMvc.perform(delete("/api/v1/admin/member/risk/blacklist/" + betBlacklistId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/h5/game/lottery/bet")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roomCode", "501",
                                "issueNo", issueNo,
                                "playCode", "SIDE",
                                "betContent", "DRAGON",
                                "betAmount", new BigDecimal("10")
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 4. R1 IP 白名单 CRUD
        String whiteIp = "198.51.100." + (1 + (int) (System.currentTimeMillis() % 200));
        MvcResult whiteRes = mockMvc.perform(post("/api/v1/admin/system/ip-whitelist")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ipAddress", whiteIp,
                                "remark", "测试白名单"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long whiteId = readData(whiteRes).asLong();

        mockMvc.perform(get("/api/v1/admin/system/ip-whitelist")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .header("X-Forwarded-For", whiteIp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(delete("/api/v1/admin/system/ip-whitelist/" + whiteId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .header("X-Forwarded-For", whiteIp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 5. R2 后台查看/解绑会员提现账户 & 下级树
        MvcResult bindCardRes = mockMvc.perform(post("/api/v1/h5/finance/bank-cards")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bankName", "ICBC",
                                "accountName", "P1UserA",
                                "cardNo", "622202" + suffix,
                                "accountType", "BANK",
                                "isDefault", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long cardId = readData(bindCardRes).asLong();

        MvcResult adminCardsRes = mockMvc.perform(get("/api/v1/admin/member/users/" + userAId + "/bank-cards")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Assertions.assertEquals(1, readData(adminCardsRes).size());
        Assertions.assertEquals("BANK", readData(adminCardsRes).get(0).get("cardType").asText());

        MvcResult subRes = mockMvc.perform(get("/api/v1/admin/member/users/" + userAId + "/subordinates")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Assertions.assertTrue(readData(subRes).size() >= 1);
        Assertions.assertEquals(accB, readData(subRes).get(0).get("account").asText());

        mockMvc.perform(delete("/api/v1/admin/member/users/" + userAId + "/bank-cards/" + cardId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult afterUnbindRes = mockMvc.perform(get("/api/v1/admin/member/users/" + userAId + "/bank-cards")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        Assertions.assertEquals(0, readData(afterUnbindRes).size());

        // 6. R3 积分流水 & 收货地址簿 CRUD
        jdbcTemplate.update(
                "INSERT INTO mall_score_ledger (user_id, biz_type, biz_no, delta, score_after, remark, create_time) VALUES (?, 'BET_EARN', ?, 100, 100, '下注积分奖励', ?)",
                userAId, "P1PTS" + suffix, LocalDateTime.now(ZoneOffset.UTC)
        );
        MvcResult ptsRes = mockMvc.perform(get("/api/v1/h5/mall/points-records")
                        .param("page", "1")
                        .param("size", "15")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode ptsData = readData(ptsRes);
        Assertions.assertEquals(1L, ptsData.get("total").asLong());
        Assertions.assertEquals(100L, ptsData.get("records").get(0).get("changePoints").asLong());

        MvcResult addrRes = mockMvc.perform(post("/api/v1/h5/mall/addresses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "receiverName", "张三",
                                "receiverPhone", "13800138000",
                                "detailAddress", "上海市浦东新区测试路88号",
                                "isDefault", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long addrId = readData(addrRes).get("id").asLong();

        mockMvc.perform(get("/api/v1/h5/mall/addresses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        mockMvc.perform(delete("/api/v1/h5/mall/addresses/" + addrId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 7. R3 超级大奖（含 ACTIVITY 黑名单拦截验证）
        jdbcTemplate.update(
                "INSERT INTO act_super_jackpot (user_id, game_code, bet_amount, win_multiplier, bonus_amount, status, created_at) VALUES (?, 'DRAGON_TIGER', 100.0000, 50.00, 88.0000, 'CLAIMABLE', ?)",
                userAId, LocalDateTime.now(ZoneOffset.UTC)
        );
        MvcResult sjListRes = mockMvc.perform(get("/api/v1/h5/activity/super-jackpots")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();
        Long jackpotId = readData(sjListRes).get(0).get("id").asLong();

        // 加入 ACTIVITY 黑名单 -> 拦截领奖
        MvcResult actBlRes = mockMvc.perform(post("/api/v1/admin/member/risk/blacklist")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", userAId,
                                "username", accA,
                                "blockType", "ACTIVITY",
                                "reason", "测试活动风控"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        Long actBlacklistId = readData(actBlRes).asLong();

        mockMvc.perform(post("/api/v1/h5/activity/super-jackpots/" + jackpotId + "/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40300));

        // 解除 ACTIVITY 黑名单 -> 正常领奖
        mockMvc.perform(delete("/api/v1/admin/member/risk/blacklist/" + actBlacklistId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/h5/activity/super-jackpots/" + jackpotId + "/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.status").value("CLAIMED"));

        // 重复领奖拦截
        mockMvc.perform(post("/api/v1/h5/activity/super-jackpots/" + jackpotId + "/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50001));

        // 8. R3 代理自建礼包码扣款与核销
        BigDecimal balanceBeforeGift = jdbcTemplate.queryForObject(
                "SELECT balance FROM finance_wallet WHERE user_id = ?", BigDecimal.class, userAId);
        MvcResult giftCreateRes = mockMvc.perform(post("/api/v1/h5/growth/gift-codes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "totalAmount", new BigDecimal("50"),
                                "maxCount", 5
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String agentGiftCode = readData(giftCreateRes).get("code").asText();
        BigDecimal balanceAfterGift = jdbcTemplate.queryForObject(
                "SELECT balance FROM finance_wallet WHERE user_id = ?", BigDecimal.class, userAId);
        Assertions.assertEquals(0, balanceBeforeGift.subtract(new BigDecimal("50")).compareTo(balanceAfterGift));

        mockMvc.perform(get("/api/v1/h5/growth/gift-codes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].code").value(agentGiftCode));

        mockMvc.perform(post("/api/v1/h5/activity/gift-codes/redeem")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", agentGiftCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 9. R4 帮助中心与意见反馈
        mockMvc.perform(get("/api/v1/h5/ops/help-articles")
                        .param("category", "GUIDE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(1));

        MvcResult articleSaveRes = mockMvc.perform(post("/api/v1/admin/ops/help-articles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "category", "GUIDE",
                                "title", "测试帮助文章",
                                "content", "测试内容",
                                "sortOrder", 10,
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long articleId = readData(articleSaveRes).asLong();

        mockMvc.perform(get("/api/v1/admin/ops/help-articles")
                        .param("title", "测试帮助")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(1));

        mockMvc.perform(delete("/api/v1/admin/ops/help-articles/" + articleId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult fbCreateRes = mockMvc.perform(post("/api/v1/h5/ops/feedbacks")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "充值到账咨询",
                                "content", "请问多久到账？"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long feedbackId = readData(fbCreateRes).get("id").asLong();

        mockMvc.perform(post("/api/v1/admin/ops/feedbacks/" + feedbackId + "/reply")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "replyContent", "通常1-3分钟内自动到账"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/h5/ops/feedbacks")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].status").value("REPLIED"))
                .andExpect(jsonPath("$.data[0].replyContent").value("通常1-3分钟内自动到账"));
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

    private String loginH5WithIp(String account, String password, String ip, String ua) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/h5/auth/login")
                        .header("X-Forwarded-For", ip)
                        .header("User-Agent", ua)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "password", password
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
