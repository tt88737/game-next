package com.gamenext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.finance.entity.FinanceRechargeOrder;
import com.gamenext.finance.mapper.FinanceRechargeOrderMapper;
import com.gamenext.game.entity.GameLotteryBet;
import com.gamenext.game.mapper.GameLotteryBetMapper;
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
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec38WaveBBackendIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private GameLotteryBetMapper gameLotteryBetMapper;

    @Autowired
    private FinanceRechargeOrderMapper financeRechargeOrderMapper;

    @Test
    void shouldSupportWakeupRadarFirstLossBackAndChampionshipTiersBots() throws Exception {
        String adminToken = loginAdmin();
        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);
        String memberAccount = "waveb_" + suffix;
        String memberToken = registerAndLogin(memberAccount);

        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM member_user WHERE account = ?", Long.class, memberAccount);
        Assertions.assertNotNull(userId);

        // 1. 沉默会员唤醒雷达与批量唤醒
        LocalDateTime tenDaysAgo = LocalDateTime.now(ZoneOffset.UTC).minusDays(10);
        jdbcTemplate.update("UPDATE member_user SET create_time = ? WHERE id = ?", tenDaysAgo, userId);
        jdbcTemplate.update("UPDATE member_login_log SET created_at = ? WHERE user_id = ?", tenDaysAgo, userId);

        MvcResult radarRes = mockMvc.perform(get("/api/v1/admin/member/wakeup-radar")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("inactiveDays", "7")
                        .param("onlyNeverRecharged", "true")
                        .param("page", "1")
                        .param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode radarRecords = readData(radarRes).get("records");
        boolean foundInRadar = false;
        for (JsonNode item : radarRecords) {
            if (item.get("userId").asLong() == userId) {
                foundInRadar = true;
                Assertions.assertTrue(item.get("inactiveDays").asLong() >= 7);
                break;
            }
        }
        Assertions.assertTrue(foundInRadar, "沉默会员应出现在唤醒雷达列表中");

        mockMvc.perform(post("/api/v1/admin/member/wakeup-batch")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userIds", List.of(userId),
                                "sendSiteMessage", true,
                                "messageTitle", "老友回归专属福利",
                                "messageContent", "系统为您派发了 18.88 元唤醒彩金，请查收！",
                                "bonusAmount", 18.88,
                                "turnoverMultiplier", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.processedCount").value(1))
                .andExpect(jsonPath("$.data.messageCount").value(1))
                .andExpect(jsonPath("$.data.bonusCount").value(1));

        Integer msgCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_site_message WHERE user_id = ? AND title = ?",
                Integer.class, userId, "老友回归专属福利");
        Assertions.assertEquals(1, msgCount);

        BigDecimal walletAfterWakeup = jdbcTemplate.queryForObject(
                "SELECT balance FROM finance_wallet WHERE user_id = ?", BigDecimal.class, userId);
        Assertions.assertNotNull(walletAfterWakeup);
        Assertions.assertEquals(0, walletAfterWakeup.compareTo(new BigDecimal("18.8800")));

        // 2. 首充当日净负盈利兜底包
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime firstRechargeTime = now.minusHours(2);
        FinanceRechargeOrder rechargeOrder = new FinanceRechargeOrder();
        rechargeOrder.setOrderNo("RCG_WAVEB_" + suffix);
        rechargeOrder.setUserId(userId);
        rechargeOrder.setAmount(new BigDecimal("500.00"));
        rechargeOrder.setChannelName("USDT");
        rechargeOrder.setStatus(FinanceRechargeOrder.STATUS_APPROVED);
        rechargeOrder.setAuditBy("admin");
        rechargeOrder.setAuditTime(firstRechargeTime);
        rechargeOrder.setRemark("test first recharge");
        rechargeOrder.setCreateTime(firstRechargeTime);
        financeRechargeOrderMapper.insert(rechargeOrder);

        GameLotteryBet bet = new GameLotteryBet();
        bet.setOrderNo("BET_WAVEB_" + suffix);
        bet.setUserId(userId);
        bet.setGameKind("PK10");
        bet.setRoomCode("HALL_A");
        bet.setIssueNo("20261229001");
        bet.setPlayCode("BIG");
        bet.setBetContent("BIG");
        bet.setBetAmount(new BigDecimal("400.00"));
        bet.setFeeAmount(BigDecimal.ZERO);
        bet.setRealBetAmount(new BigDecimal("400.00"));
        bet.setOdds(new BigDecimal("1.98"));
        bet.setWinAmount(new BigDecimal("100.00"));
        bet.setStatus(GameLotteryBet.STATUS_WIN);
        bet.setCreateTime(firstRechargeTime.plusMinutes(20));
        bet.setSettleTime(firstRechargeTime.plusMinutes(25));
        gameLotteryBetMapper.insert(bet);

        mockMvc.perform(get("/api/v1/h5/activity/first-loss-back")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.enabled").value(true))
                .andExpect(jsonPath("$.data.eligible").value(true))
                .andExpect(jsonPath("$.data.claimed").value(false))
                .andExpect(jsonPath("$.data.lossAmount").value(300.0))
                .andExpect(jsonPath("$.data.rewardAmount").value(30.0));

        mockMvc.perform(post("/api/v1/h5/activity/first-loss-back/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.amount").value(30.0));

        // 幂等防重：再次领取应拒绝
        mockMvc.perform(post("/api/v1/h5/activity/first-loss-back/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50001));

        // 3. 锦标赛多档奖励阶梯与热场陪跑
        MvcResult champCreateRes = mockMvc.perform(post("/api/v1/admin/activity/championship/create")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "WaveB阶梯锦标赛" + suffix,
                                "startTime", now.minusDays(1).toString(),
                                "endTime", now.plusDays(7).toString(),
                                "prizePool", 10000
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.fillVirtualBots").value(1))
                .andReturn();
        long champId = readData(champCreateRes).get("id").asLong();
        Assertions.assertTrue(readData(champCreateRes).get("rewardTiersJson").asText().contains("0.50"));

        mockMvc.perform(post("/api/v1/h5/activity/championship/" + champId + "/apply")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/h5/activity/championship/" + champId + "/ranks")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(5));

        MvcResult ranksRes = mockMvc.perform(get("/api/v1/h5/activity/championship/" + champId + "/detail")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode ranksData = readData(ranksRes);
        JsonNode ranks = ranksData.get("ranks");
        Assertions.assertEquals(5, ranks.size(), "开启热场陪跑且真实人数不足5人时应补齐至5人");
        Assertions.assertTrue(ranks.get(0).get("isBot").asBoolean());
        Assertions.assertEquals(5, ranksData.get("myRank").asInt());
        Assertions.assertEquals(0, ranksData.get("myScore").decimalValue().compareTo(BigDecimal.ZERO));
        Assertions.assertTrue(ranksData.get("gapToPrev").decimalValue().compareTo(BigDecimal.ZERO) > 0);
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

    private String registerAndLogin(String account) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "password", "Pass@1234",
                                "nickname", account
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
