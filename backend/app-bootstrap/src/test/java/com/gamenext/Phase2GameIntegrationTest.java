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
class Phase2GameIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FinanceWalletMapper walletMapper;

    @Autowired
    private GameLotteryIssueMapper issueMapper;

    @Test
    void shouldPassPhase2LotteryEngineAndThirdGameSimClosedLoop() throws Exception {
        // 1. 登录 Admin 与注册 H5 玩家
        String adminToken = loginAdmin();
        MvcResult regRes = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", "gameplayer01",
                                "password", "Player@123",
                                "nickname", "彩票玩家"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode regData = readData(regRes);
        String h5Token = regData.get("token").asText();
        Long userId = regData.get("userId").asLong();

        // 人工加款 1000.00 并预设 required_turnover = 200.0000 用于验证打码扣减
        mockMvc.perform(post("/api/v1/admin/finance/manual-adjust")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", userId,
                                "adjustType", "ADD",
                                "amount", "1000.00",
                                "remark", "Phase2测试初始资金"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        FinanceWallet walletInit = walletMapper.selectById(userId);
        walletInit.setRequiredTurnover(new BigDecimal("200.0000"));
        walletMapper.updateById(walletInit);

        // 2. WinGo (104=600s) 下注 100.00 GREEN -> 预设开 5 (半赔 1.5x -> 98 * 1.5 = 147.0000)
        JsonNode wingoCur = getCurrentIssue(h5Token, "104");
        Long wingoIssueId = wingoCur.get("issueId").asLong();
        String wingoIssueNo = wingoCur.get("issueNo").asText();

        mockMvc.perform(post("/api/v1/h5/game/lottery/bet")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roomCode", "104",
                                "issueNo", wingoIssueNo,
                                "playCode", "COLOR",
                                "betContent", "GREEN",
                                "betAmount", "100.00"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.feeAmount").value(2.0))
                .andExpect(jsonPath("$.data.realBetAmount").value(98.0));

        // 校验余额 900.0000 与打码量扣减 200 - 98 = 102.0000
        FinanceWallet afterBetWallet = walletMapper.selectById(userId);
        Assertions.assertEquals(0, new BigDecimal("900.0000").compareTo(afterBetWallet.getBalance()));
        Assertions.assertEquals(0, new BigDecimal("102.0000").compareTo(afterBetWallet.getRequiredTurnover()));

        presetIssue(adminToken, wingoIssueId, "5");
        drawNow(adminToken, wingoIssueId);

        // 并发二次开奖同一期号：必被防重拦截 (50001)
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch latch = new CountDownLatch(1);
        List<Future<Integer>> drawFutures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            drawFutures.add(pool.submit(() -> {
                latch.await();
                MvcResult res = mockMvc.perform(post("/api/v1/admin/game/lottery/issues/" + wingoIssueId + "/draw-now")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                        .andReturn();
                return objectMapper.readTree(res.getResponse().getContentAsString()).get("code").asInt();
            }));
        }
        latch.countDown();
        for (Future<Integer> f : drawFutures) {
            Assertions.assertEquals(50001, f.get());
        }
        pool.shutdown();

        // 900 + 147 = 1047.0000
        assertWalletAndLedgerInvariant(userId, new BigDecimal("1047.0000"));

        // 3. TrxWinGo (404=600s) 下注 100.00 NUMBER 7 -> 预设 7 (9x -> 882.0000)，校验区块哈希
        JsonNode trxCur = getCurrentIssue(h5Token, "404");
        Long trxIssueId = trxCur.get("issueId").asLong();
        String trxIssueNo = trxCur.get("issueNo").asText();
        placeBetOk(h5Token, "404", trxIssueNo, "NUMBER", "7", "100.00");
        presetIssue(adminToken, trxIssueId, "7");
        drawNow(adminToken, trxIssueId);

        GameLotteryIssue trxDrawn = issueMapper.selectById(trxIssueId);
        JsonNode trxDetail = objectMapper.readTree(trxDrawn.getDrawDetailJson());
        String blockHash = trxDetail.get("blockHash").asText();
        Assertions.assertEquals(64, blockHash.length());
        Assertions.assertTrue(blockHash.endsWith("7"));
        // 1047 - 100 + 882 = 1829.0000
        assertWalletAndLedgerInvariant(userId, new BigDecimal("1829.0000"));

        // 4. 5D (304=600s) 下注 POS_A=3 (9x) -> 预设 3,9,9,9,9
        JsonNode fiveDCur = getCurrentIssue(h5Token, "304");
        Long fiveDIssueId = fiveDCur.get("issueId").asLong();
        placeBetOk(h5Token, "304", fiveDCur.get("issueNo").asText(), "POS_A", "3", "100.00");
        presetIssue(adminToken, fiveDIssueId, "3,9,9,9,9");
        drawNow(adminToken, fiveDIssueId);
        // 1829 - 100 + 882 = 2611.0000
        assertWalletAndLedgerInvariant(userId, new BigDecimal("2611.0000"));

        // 5. K3 (204=600s) 下注 SUM=BIG (2x -> 196.0000) -> 预设 6,6,6 (和18 BIG)
        JsonNode k3Cur = getCurrentIssue(h5Token, "204");
        Long k3IssueId = k3Cur.get("issueId").asLong();
        placeBetOk(h5Token, "204", k3Cur.get("issueNo").asText(), "SUM", "BIG", "100.00");
        presetIssue(adminToken, k3IssueId, "6,6,6");
        drawNow(adminToken, k3IssueId);
        // 2611 - 100 + 196 = 2707.0000
        assertWalletAndLedgerInvariant(userId, new BigDecimal("2707.0000"));

        // 6. 边界校验：余额不足拦截 (50002)
        JsonNode openWinGo = getCurrentIssue(h5Token, "104");
        mockMvc.perform(post("/api/v1/h5/game/lottery/bet")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roomCode", "104",
                                "issueNo", openWinGo.get("issueNo").asText(),
                                "playCode", "BIG_SMALL",
                                "betContent", "BIG",
                                "betAmount", "99999.00"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50002));

        // 边界校验：封盘拦截 (50000)
        Long closedIssueId = openWinGo.get("issueId").asLong();
        GameLotteryIssue toClose = issueMapper.selectById(closedIssueId);
        toClose.setStatus(GameLotteryIssue.STATUS_CLOSED);
        toClose.setCloseTime(LocalDateTime.now(ZoneOffset.UTC).minusSeconds(10));
        issueMapper.updateById(toClose);

        mockMvc.perform(post("/api/v1/h5/game/lottery/bet")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roomCode", "104",
                                "issueNo", toClose.getIssueNo(),
                                "playCode", "BIG_SMALL",
                                "betContent", "BIG",
                                "betAmount", "10.00"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        assertWalletAndLedgerInvariant(userId, new BigDecimal("2707.0000"));

        // 7. 三方游戏大厅与 GameSim 闭环
        MvcResult catalogRes = mockMvc.perform(get("/api/v1/h5/game/third/catalog")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(6))
                .andReturn();
        Long aviatorId = readData(catalogRes).get(0).get("id").asLong();

        // GameSim 必赢局：下注 10.00，派奖 18.00 -> 2707 - 10 + 18 = 2715.0000
        String simReq = objectMapper.writeValueAsString(Map.of(
                "roundOrderNo", "SIM-ROUND-0001",
                "gameCode", "AVIATOR",
                "betAmount", "10.00",
                "outcome", "WIN"
        ));
        mockMvc.perform(post("/api/v1/h5/game/third/sim-round")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(simReq))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.outcome").value("WIN"))
                .andExpect(jsonPath("$.data.winAmount").value(18.0));

        assertWalletAndLedgerInvariant(userId, new BigDecimal("2715.0000"));

        // 相同 roundOrderNo 幂等拦截 (40900)
        mockMvc.perform(post("/api/v1/h5/game/third/sim-round")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(simReq))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40900));

        assertWalletAndLedgerInvariant(userId, new BigDecimal("2715.0000"));

        // 后台切换为维护状态后，H5 试玩被拦截
        mockMvc.perform(post("/api/v1/admin/game/third/catalog/" + aviatorId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/h5/game/third/sim-round")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roundOrderNo", "SIM-ROUND-0002",
                                "gameCode", "AVIATOR",
                                "betAmount", "10.00",
                                "outcome", "WIN"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        // 8. 校验查询接口
        mockMvc.perform(get("/api/v1/h5/game/lottery/history")
                        .param("roomCode", "104")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/h5/game/lottery/my-bets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records.length()").value(4));

        mockMvc.perform(get("/api/v1/h5/game/third/my-rounds")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records.length()").value(1));

        mockMvc.perform(get("/api/v1/admin/game/lottery/issues")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/admin/game/lottery/bets")
                        .param("memberAccount", "gameplayer01")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records.length()").value(4));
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

    private JsonNode getCurrentIssue(String h5Token, String roomCode) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/h5/game/lottery/current")
                        .param("roomCode", roomCode)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res);
    }

    private void placeBetOk(String h5Token, String roomCode, String issueNo,
                            String playCode, String betContent, String betAmount) throws Exception {
        mockMvc.perform(post("/api/v1/h5/game/lottery/bet")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roomCode", roomCode,
                                "issueNo", issueNo,
                                "playCode", playCode,
                                "betContent", betContent,
                                "betAmount", betAmount
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    private void presetIssue(String adminToken, Long issueId, String presetResult) throws Exception {
        mockMvc.perform(post("/api/v1/admin/game/lottery/issues/" + issueId + "/preset")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("presetResult", presetResult))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    private void drawNow(String adminToken, Long issueId) throws Exception {
        mockMvc.perform(post("/api/v1/admin/game/lottery/issues/" + issueId + "/draw-now")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    private void assertWalletAndLedgerInvariant(Long userId, BigDecimal expectedBalance) {
        FinanceWallet wallet = walletMapper.selectById(userId);
        Assertions.assertNotNull(wallet);
        Assertions.assertEquals(0, expectedBalance.compareTo(wallet.getBalance()),
                "可用余额应为 " + expectedBalance + "，实际为 " + wallet.getBalance());
        BigDecimal ledgerSum = walletMapper.sumLedgerDeltaByUserId(userId);
        Assertions.assertEquals(0, wallet.getBalance().compareTo(ledgerSum),
                "账实不守恒：balance=" + wallet.getBalance() + ", ledgerSum=" + ledgerSum);
    }

    private JsonNode readData(MvcResult res) throws Exception {
        JsonNode root = objectMapper.readTree(res.getResponse().getContentAsString());
        return root.get("data");
    }
}
