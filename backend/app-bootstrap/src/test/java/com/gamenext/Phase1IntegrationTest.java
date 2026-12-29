package com.gamenext;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.finance.entity.FinanceWallet;
import com.gamenext.finance.mapper.FinanceWalletMapper;
import com.gamenext.system.entity.SysConfig;
import com.gamenext.system.mapper.SysConfigMapper;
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
class Phase1IntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FinanceWalletMapper walletMapper;

    @Autowired
    private SysConfigMapper sysConfigMapper;

    @Test
    void shouldPassFullPhase1ClosedLoopAndConcurrencyInvariants() throws Exception {
        // ========== 用例 1：后台动态 RBAC 登录、菜单与权限隔离 ==========
        String adminLoginJson = objectMapper.writeValueAsString(Map.of(
                "username", "admin",
                "password", "Admin@123"
        ));
        MvcResult adminLoginRes = mockMvc.perform(post("/api/v1/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adminLoginJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String adminToken = readData(adminLoginRes).get("token").asText();

        mockMvc.perform(get("/api/v1/admin/auth/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(9));

        mockMvc.perform(get("/api/v1/admin/member/page")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // ========== 用例 2：H5 注册登录 -> 充值下单 -> 并发审批防重审 ==========
        String registerJson = objectMapper.writeValueAsString(Map.of(
                "account", "player001",
                "password", "Player@123",
                "nickname", "测试玩家"
        ));
        MvcResult regRes = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode regData = readData(regRes);
        String h5Token = regData.get("token").asText();
        Long memberId = regData.get("userId").asLong();

        // 越权隔离：H5 Token 访问 Admin 接口必须被拒
        mockMvc.perform(get("/api/v1/admin/member/page")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isUnauthorized());

        // 发起充值 100.00
        String rechargeJson = objectMapper.writeValueAsString(Map.of(
                "amount", "100.00",
                "channelName", "UPI-FAST",
                "remark", "首充测试"
        ));
        MvcResult rechargeRes = mockMvc.perform(post("/api/v1/h5/finance/recharge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(rechargeJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long rechargeId = readData(rechargeRes).get("id").asLong();

        // 并发二次审批同一充值订单：仅 1 个成功，1 个返回 50001
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            futures.add(pool.submit(() -> {
                startLatch.await();
                MvcResult res = mockMvc.perform(post("/api/v1/admin/finance/recharge/" + rechargeId + "/approve")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"remark\":\"并发审批测试\"}"))
                        .andReturn();
                return objectMapper.readTree(res.getResponse().getContentAsString()).get("code").asInt();
            }));
        }
        startLatch.countDown();
        List<Integer> codes = new ArrayList<>();
        for (Future<Integer> f : futures) {
            codes.add(f.get());
        }
        pool.shutdown();

        Assertions.assertEquals(1, codes.stream().filter(c -> c == 0).count(), "并发审批只能有 1 次成功");
        Assertions.assertEquals(1, codes.stream().filter(c -> c == 50001).count(), "并发审批另 1 次必须被拦截");

        assertWalletAndLedgerInvariant(memberId, new BigDecimal("100.0000"), BigDecimal.ZERO);

        // ========== 用例 3：H5 绑卡 -> 两笔提现 -> 超额拦截 -> 通过/驳回退回 -> 账实守恒 ==========
        String cardJson = objectMapper.writeValueAsString(Map.of(
                "bankName", "HDFC Bank",
                "accountName", "Test Player",
                "cardNo", "6222021234567890",
                "ifscCode", "HDFC0001234",
                "isDefault", 1
        ));
        MvcResult cardRes = mockMvc.perform(post("/api/v1/h5/finance/bank-cards")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cardJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long cardId = readData(cardRes).asLong();

        // 历史用例使用 30/20/60 小额提现，临时放宽 min_withdraw_amount 为 10 并在提现段后恢复 100
        sysConfigMapper.update(null, new LambdaUpdateWrapper<SysConfig>()
                .eq(SysConfig::getConfigKey, "min_withdraw_amount")
                .set(SysConfig::getConfigValue, "10"));
        try {
            mockMvc.perform(post("/api/v1/admin/finance/turnover/adjust")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "userId", memberId,
                                    "mode", "CLEAR",
                                    "amount", 0,
                                    "remark", "Phase1用例清零打码"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            Long withdrawId1 = createWithdraw(h5Token, cardId, "30.00");
            Long withdrawId2 = createWithdraw(h5Token, cardId, "20.00");
            assertWalletAndLedgerInvariant(memberId, new BigDecimal("50.0000"), new BigDecimal("50.0000"));

            // 超额提现 60.00 被拦截
            String overWithdrawJson = objectMapper.writeValueAsString(Map.of(
                    "bankCardId", cardId,
                    "amount", "60.00"
            ));
            mockMvc.perform(post("/api/v1/h5/finance/withdraw")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(overWithdrawJson))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(50002));

            // 第一笔提现审核通过（核销冻结 30）
            mockMvc.perform(post("/api/v1/admin/finance/withdraw/" + withdrawId1 + "/approve")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));
            assertWalletAndLedgerInvariant(memberId, new BigDecimal("50.0000"), new BigDecimal("20.0000"));

            // 第二笔提现审核驳回（退回可用 20 并写退回流水）
            mockMvc.perform(post("/api/v1/admin/finance/withdraw/" + withdrawId2 + "/reject")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"remark\":\"信息核验不通过\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));
            assertWalletAndLedgerInvariant(memberId, new BigDecimal("70.0000"), BigDecimal.ZERO);

            // 人工调账 +10.00 与 -5.00，最终余额 75.0000
        mockMvc.perform(post("/api/v1/admin/finance/manual-adjust")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", memberId,
                                "adjustType", "ADD",
                                "amount", "10.00",
                                "remark", "测试加款"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/admin/finance/manual-adjust")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", memberId,
                                "adjustType", "SUB",
                                "amount", "5.00",
                                "remark", "测试减款"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        assertWalletAndLedgerInvariant(memberId, new BigDecimal("75.0000"), BigDecimal.ZERO);

        // 查询双端钱包与流水列表
        mockMvc.perform(get("/api/v1/h5/member/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/h5/finance/wallet")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.balance").value(75.0));

        mockMvc.perform(get("/api/v1/h5/finance/ledger/page")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/admin/finance/ledger/page")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 并发提现防超扣：当前余额 75.00，并发发起两笔 50.00 提现，仅允许 1 笔成功
        ExecutorService withdrawPool = Executors.newFixedThreadPool(2);
        CountDownLatch withdrawLatch = new CountDownLatch(1);
        List<Future<Integer>> withdrawFutures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            withdrawFutures.add(withdrawPool.submit(() -> {
                withdrawLatch.await();
                MvcResult res = mockMvc.perform(post("/api/v1/h5/finance/withdraw")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of(
                                        "bankCardId", cardId,
                                        "amount", "50.00"
                                ))))
                        .andReturn();
                return objectMapper.readTree(res.getResponse().getContentAsString()).get("code").asInt();
            }));
        }
        withdrawLatch.countDown();
        List<Integer> withdrawCodes = new ArrayList<>();
        for (Future<Integer> f : withdrawFutures) {
            withdrawCodes.add(f.get());
        }
        withdrawPool.shutdown();

            Assertions.assertEquals(1, withdrawCodes.stream().filter(c -> c == 0).count(), "并发提现只能有 1 笔成功");
            Assertions.assertEquals(1, withdrawCodes.stream().filter(c -> c == 50002).count(), "并发提现另 1 笔必须被拦截");
            assertWalletAndLedgerInvariant(memberId, new BigDecimal("25.0000"), new BigDecimal("50.0000"));
        } finally {
            sysConfigMapper.update(null, new LambdaUpdateWrapper<SysConfig>()
                    .eq(SysConfig::getConfigKey, "min_withdraw_amount")
                    .set(SysConfig::getConfigValue, "100"));
        }

        // 管理端用户与角色接口
        mockMvc.perform(get("/api/v1/admin/system/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/admin/system/users")
                        .param("username", "admin")
                        .param("status", "1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records.length()").value(1));

        // 校验管理端会员列表包含钱包余额字段
        mockMvc.perform(get("/api/v1/admin/member/page")
                        .param("account", "player001")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records[0].balance").value(25.0))
                .andExpect(jsonPath("$.data.records[0].frozenBalance").value(50.0))
                .andExpect(jsonPath("$.data.records[0].requiredTurnover").value(0.0));

        // 校验账变流水按 bizOrderNo 前缀过滤
        mockMvc.perform(get("/api/v1/admin/finance/ledger/page")
                        .param("bizOrderNo", "RCG")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records.length()").value(1));
    }

    private Long createWithdraw(String h5Token, Long cardId, String amount) throws Exception {
        String json = objectMapper.writeValueAsString(Map.of(
                "bankCardId", cardId,
                "amount", amount
        ));
        MvcResult res = mockMvc.perform(post("/api/v1/h5/finance/withdraw")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res).get("id").asLong();
    }

    private void assertWalletAndLedgerInvariant(Long memberId,
                                                BigDecimal expectedBalance,
                                                BigDecimal expectedFrozen) {
        FinanceWallet wallet = walletMapper.selectById(memberId);
        Assertions.assertNotNull(wallet);
        Assertions.assertEquals(0, expectedBalance.compareTo(wallet.getBalance()),
                "可用余额不符: expected=" + expectedBalance + ", actual=" + wallet.getBalance());
        Assertions.assertEquals(0, expectedFrozen.compareTo(wallet.getFrozenBalance()),
                "冻结余额不符: expected=" + expectedFrozen + ", actual=" + wallet.getFrozenBalance());

        BigDecimal ledgerSum = walletMapper.sumLedgerDeltaByUserId(memberId);
        Assertions.assertEquals(0, wallet.getBalance().compareTo(ledgerSum),
                "账实不守恒! balance=" + wallet.getBalance() + ", SUM(delta)=" + ledgerSum);
    }

    private JsonNode readData(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("data");
    }
}
