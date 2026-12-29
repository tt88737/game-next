package com.gamenext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.finance.entity.FinanceWallet;
import com.gamenext.finance.mapper.FinanceWalletMapper;
import com.gamenext.game.entity.GameLotteryIssue;
import com.gamenext.game.mapper.GameLotteryIssueMapper;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase3GrowthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private FinanceWalletMapper walletMapper;

    @Autowired
    private GameLotteryIssueMapper issueMapper;

    @Test
    void shouldPassPhase3AgentRebateVipGrowthAndWashClosedLoop() throws Exception {
        String adminToken = loginAdmin();

        // 1. 账号 A 注册（顶级代理）
        JsonNode regA = register("agentA01", "Pass@1234", "代理A", null);
        String tokenA = regA.get("token").asText();
        Long userIdA = regA.get("userId").asLong();
        String inviteCodeA = regA.get("inviteCode").asText();
        Assertions.assertEquals(8, inviteCodeA.length());

        // 无效邀请码拦截
        mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", "badinv01",
                                "password", "Pass@1234",
                                "inviteCode", "NOTEXIST"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40001));

        // 2. 账号 B 用 A 的邀请码注册（1级下级），账号 C 用 B 的邀请码注册（A 的2级下级）
        JsonNode regB = register("playerB01", "Pass@1234", "玩家B", inviteCodeA);
        String tokenB = regB.get("token").asText();
        Long userIdB = regB.get("userId").asLong();
        String inviteCodeB = regB.get("inviteCode").asText();

        JsonNode regC = register("playerC01", "Pass@1234", "玩家C", inviteCodeB);
        String tokenC = regC.get("token").asText();
        Long userIdC = regC.get("userId").asLong();

        // 3. 账号 B 充值 1000.00 并由 Admin 审核通过 -> 触发 1000*10=10000 经验，自动升 VIP2
        MvcResult rechargeCreateRes = mockMvc.perform(post("/api/v1/h5/finance/recharge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", "1000.00",
                                "channelName", "USDT"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long rechargeIdB = readData(rechargeCreateRes).get("id").asLong();

        mockMvc.perform(post("/api/v1/admin/finance/recharge/" + rechargeIdB + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("remark", "测试充值入账"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 4. 账号 B 在 GameSim 下注 1000.00（LOSE）-> A 获 1 级返佣 6.0000；B 经验 +1000=11000；B 洗码池 +1000
        jdbcTemplate.update("UPDATE sys_config SET config_value = '0' WHERE config_key = 'rebate_anti_self_brush'");
        try {
            mockMvc.perform(post("/api/v1/h5/game/third/sim-round")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "gameCode", "FORTUNE_TIGER",
                                    "roundOrderNo", "SIM_P3_0001",
                                    "betAmount", "1000.00",
                                    "outcome", "LOSE"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));
        } finally {
            jdbcTemplate.update("UPDATE sys_config SET config_value = '1' WHERE config_key = 'rebate_anti_self_brush'");
        }

        // 5. 账号 C 人工加款 200 并下注彩票 100.00（有效投注 98.00）并开奖结算
        mockMvc.perform(post("/api/v1/admin/finance/manual-adjust")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", userIdC,
                                "adjustType", "ADD",
                                "amount", "200.00",
                                "remark", "C初始资金"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult curIssueRes = mockMvc.perform(get("/api/v1/h5/game/lottery/current")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenC)
                        .param("roomCode", "104"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode curIssue = readData(curIssueRes);
        Long issueId = curIssue.get("issueId").asLong();
        String issueNo = curIssue.get("issueNo").asText();

        GameLotteryIssue issue = issueMapper.selectById(issueId);
        issue.setStatus(GameLotteryIssue.STATUS_OPEN);
        issue.setCloseTime(LocalDateTime.now(ZoneOffset.UTC).plusMinutes(5));
        issue.setPresetResult("2");
        issueMapper.updateById(issue);

        mockMvc.perform(post("/api/v1/h5/game/lottery/bet")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenC)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roomCode", "104",
                                "issueNo", issueNo,
                                "playCode", "COLOR",
                                "betContent", "RED",
                                "betAmount", "100.00"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        jdbcTemplate.update("UPDATE sys_config SET config_value = '0' WHERE config_key = 'rebate_anti_self_brush'");
        try {
            mockMvc.perform(post("/api/v1/admin/game/lottery/issues/" + issueId + "/draw-now")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));
        } finally {
            jdbcTemplate.update("UPDATE sys_config SET config_value = '1' WHERE config_key = 'rebate_anti_self_brush'");
        }

        // 6. 校验账号 A 推广概览与团队列表：1级1人、团队2人、待领返佣 6.0000 + 98*0.0030(0.2940) = 6.2940
        MvcResult overviewARes = mockMvc.perform(get("/api/v1/h5/growth/promotion/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode overviewA = readData(overviewARes);
        Assertions.assertEquals(1L, overviewA.get("directCount").asLong());
        Assertions.assertEquals(2L, overviewA.get("teamCount").asLong());
        Assertions.assertEquals(0, new BigDecimal("6.2940").compareTo(overviewA.get("pendingRebate").decimalValue()));

        mockMvc.perform(get("/api/v1/h5/growth/promotion/team")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));

        // 7. 账号 A 并发领取返佣，仅 1 次成功
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch latch = new CountDownLatch(1);
        List<Future<Integer>> claimFutures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            claimFutures.add(pool.submit(() -> {
                latch.await();
                MvcResult r = mockMvc.perform(post("/api/v1/h5/growth/promotion/claim-rebate")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                        .andReturn();
                return objectMapper.readTree(r.getResponse().getContentAsString()).get("code").asInt();
            }));
        }
        latch.countDown();
        int successCount = 0;
        for (Future<Integer> f : claimFutures) {
            if (f.get() == 0) {
                successCount++;
            }
        }
        pool.shutdown();
        Assertions.assertEquals(1, successCount);

        FinanceWallet walletA = walletMapper.selectById(userIdA);
        Assertions.assertEquals(0, new BigDecimal("6.2940").compareTo(walletA.getBalance()));
        Assertions.assertEquals(0, new BigDecimal("6.2940").compareTo(walletA.getRequiredTurnover()));

        // 二次领取拦截
        mockMvc.perform(post("/api/v1/h5/growth/promotion/claim-rebate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        // 8. 账号 B VIP 概览与礼金领取（VIP2: 经验 11000）
        MvcResult vipBRes = mockMvc.perform(get("/api/v1/h5/growth/vip/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode vipB = readData(vipBRes);
        Assertions.assertEquals(2, vipB.get("vipLevel").asInt());
        Assertions.assertEquals(11000L, vipB.get("vipExp").asLong());

        // 领取 VIP1 升级礼金(18) + VIP2 升级礼金(38) + VIP2 周俸(18) + VIP2 月俸(38)
        claimVipReward(tokenB, "UPGRADE", 1, 0);
        claimVipReward(tokenB, "UPGRADE", 2, 0);
        claimVipReward(tokenB, "WEEKLY", 2, 0);
        claimVipReward(tokenB, "MONTHLY", 2, 0);
        // 重复领取 VIP2 升级礼金被唯一索引拦截
        claimVipReward(tokenB, "UPGRADE", 2, 40900);
        // 越级领取 VIP3 被拦截
        claimVipReward(tokenB, "UPGRADE", 3, 50000);

        // 9. 账号 B 洗码信息与手动洗码（1000 * 0.0030 = 3.0000 >= 1.00）
        MvcResult washBRes = mockMvc.perform(get("/api/v1/h5/growth/wash/info")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode washB = readData(washBRes);
        Assertions.assertTrue(washB.get("canClaim").asBoolean());
        Assertions.assertEquals(0, new BigDecimal("3.0000").compareTo(washB.get("estimatedWashAmount").decimalValue()));

        mockMvc.perform(post("/api/v1/h5/growth/wash/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.amount").value(3.0));

        // 清零后再次点击洗码被门槛拦截
        mockMvc.perform(post("/api/v1/h5/growth/wash/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        // 账号 C 有效投注 98 * 0.001 = 0.098 < 1.00，洗码领取被门槛拦截
        mockMvc.perform(post("/api/v1/h5/growth/wash/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenC))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        // 10. 校验账号 B 最终余额与打码量：礼金(18+38+18+38=112) + 洗码(3) = 115.0000
        FinanceWallet walletB = walletMapper.selectById(userIdB);
        Assertions.assertEquals(0, new BigDecimal("115.0000").compareTo(walletB.getBalance()));
        Assertions.assertEquals(0, new BigDecimal("115.0000").compareTo(walletB.getRequiredTurnover()));

        // 11. 管理端成长核查接口验证
        mockMvc.perform(get("/api/v1/admin/growth/rebate/records")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3));

        mockMvc.perform(get("/api/v1/admin/growth/vip/configs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(11));

        mockMvc.perform(get("/api/v1/admin/growth/vip/logs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("memberAccount", "playerB01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));

        mockMvc.perform(get("/api/v1/admin/growth/wash/records")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
    }

    private void claimVipReward(String token, String rewardType, int levelId, int expectedCode) throws Exception {
        mockMvc.perform(post("/api/v1/h5/growth/vip/claim-reward")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rewardType", rewardType,
                                "levelId", levelId
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(expectedCode));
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

    private JsonNode readData(MvcResult res) throws Exception {
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
    }
}
