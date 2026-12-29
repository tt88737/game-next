package com.gamenext;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.WalletQueryApi;
import com.gamenext.game.entity.GameProvider;
import com.gamenext.game.entity.GameThirdCatalog;
import com.gamenext.game.entity.GameThirdPullCursor;
import com.gamenext.game.entity.GameThirdRound;
import com.gamenext.game.entity.GameThirdTransferOrder;
import com.gamenext.game.entity.GameThirdWalletBalance;
import com.gamenext.game.gateway.transfer.AbstractTransferGameAdapter;
import com.gamenext.game.gateway.transfer.ThirdGameCatalogItem;
import com.gamenext.game.gateway.transfer.ThirdGameOrderItem;
import com.gamenext.game.gateway.transfer.TransferContext;
import com.gamenext.game.gateway.transfer.TransferGameAdapter;
import com.gamenext.game.gateway.transfer.TransferGameOrchestrator;
import com.gamenext.game.gateway.transfer.TransferGameRegistry;
import com.gamenext.game.gateway.transfer.TransferResult;
import com.gamenext.game.gateway.transfer.batch1.JdbTransferAdapter;
import com.gamenext.game.gateway.transfer.batch1.JiliTransferAdapter;
import com.gamenext.game.mapper.GameProviderMapper;
import com.gamenext.game.mapper.GameThirdCatalogMapper;
import com.gamenext.game.mapper.GameThirdPullCursorMapper;
import com.gamenext.game.mapper.GameThirdRoundMapper;
import com.gamenext.game.mapper.GameThirdTransferOrderMapper;
import com.gamenext.game.mapper.GameThirdWalletBalanceMapper;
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
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec41TransferEngineBatch1IntegrationTest {

    private static final List<String> BATCH1_CODES = List.of("JILI", "SPRIBE", "CQ9", "JDB", "EVO", "PG_SOFT");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private TransferGameRegistry registry;
    @Autowired
    private TransferGameOrchestrator orchestrator;
    @Autowired
    private GameProviderMapper providerMapper;
    @Autowired
    private GameThirdCatalogMapper catalogMapper;
    @Autowired
    private GameThirdRoundMapper roundMapper;
    @Autowired
    private GameThirdPullCursorMapper pullCursorMapper;
    @Autowired
    private GameThirdTransferOrderMapper transferOrderMapper;
    @Autowired
    private GameThirdWalletBalanceMapper walletBalanceMapper;
    @Autowired
    private WalletQueryApi walletQueryApi;

    @Test
    void shouldRegisterAllSixAdaptersAndVerifySigningAlgorithms() {
        for (String code : BATCH1_CODES) {
            TransferGameAdapter adapter = registry.getAdapter(code);
            Assertions.assertNotNull(adapter);
            Assertions.assertEquals(code, adapter.providerCode());
        }

        // JILI KeyG: UTC-4 yyMMd + agentId + agentKey -> MD5 hex
        LocalDateTime utcNow = LocalDateTime.of(2026, 12, 29, 2, 0, 0); // UTC-4 -> 2026-12-28 -> "261228"
        String expectedKeyG = AbstractTransferGameAdapter.md5Hex("261228testAgenttestKey");
        Assertions.assertEquals(expectedKeyG, JiliTransferAdapter.computeKeyG("testAgent", "testKey", utcNow));
        String expectedKey = "000000" + AbstractTransferGameAdapter.md5Hex("Account=u1&AgentId=testAgent" + expectedKeyG) + "000000";
        Assertions.assertEquals(expectedKey, JiliTransferAdapter.computeKey("Account=u1&AgentId=testAgent", "testAgent", "testKey", utcNow));

        // JDB AES-128-CBC/NoPadding (ZeroPadding) + URL-safe Base64 round-trip
        String sampleJson = "{\"action\":\"68\",\"parent\":\"demo_parent\",\"ts\":1700000000000}";
        String key = "1234567890abcdef";
        String iv = "abcdef1234567890";
        String cipher = JdbTransferAdapter.encryptPayload(sampleJson, key, iv);
        Assertions.assertNotNull(cipher);
        Assertions.assertFalse(cipher.contains("+"));
        Assertions.assertFalse(cipher.contains("/"));
        Assertions.assertFalse(cipher.contains("="));
        Assertions.assertEquals(sampleJson, JdbTransferAdapter.decryptPayload(cipher, key, iv));
    }

    @Test
    void shouldSupportDryRunOperationsAcrossAllSixBatch1Adapters() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        for (String code : BATCH1_CODES) {
            GameProvider provider = new GameProvider();
            provider.setProviderCode(code);
            provider.setApiGateway("https://dryrun.example.test");
            provider.setCurrency("BRL");
            provider.setLang("en");
            provider.setExtConfig("{\"dryRun\":true,\"memberPrefix\":\"gn_\",\"dryRunBalance\":\"88.5000\","
                    + "\"proxy\":\"127.0.0.1:8080:u:p\","
                    + "\"dryRunOrders\":[{\"roundOrderNo\":\"DRY_" + code + "_1\",\"userId\":999,\"gameCode\":\"DEMO\",\"betAmount\":\"10.00\",\"winAmount\":\"25.00\"}]}");

            TransferContext ctx = TransferContext.from(provider, objectMapper);
            Assertions.assertTrue(ctx.isDryRun());
            Assertions.assertNotNull(ctx.getProxySpec());
            Assertions.assertTrue(ctx.getProxySpec().hasAuth());
            Assertions.assertEquals("gn_999", ctx.resolvePlayerId(999L));
            Assertions.assertEquals(999L, ctx.extractUserId("gn_999"));

            TransferGameAdapter adapter = registry.getAdapter(code);
            Assertions.assertTrue(adapter.registerPlayer(ctx, 999L));
            Assertions.assertEquals(0, new BigDecimal("88.5000").compareTo(adapter.getBalance(ctx, 999L)));

            TransferResult dep = adapter.deposit(ctx, 999L, new BigDecimal("50.00"), "ORD_IN_" + code);
            Assertions.assertTrue(dep.isSuccess());
            Assertions.assertEquals(TransferResult.STATUS_SUCCESS, dep.getStatus());

            TransferResult wd = adapter.withdraw(ctx, 999L, new BigDecimal("20.00"), "ORD_OUT_" + code);
            Assertions.assertTrue(wd.isSuccess());

            TransferResult chk = adapter.checkTransfer(ctx, 999L, "ORD_IN_" + code);
            Assertions.assertTrue(chk.isSuccess());

            String url = adapter.launchGame(ctx, 999L, code + "_1", "REAL", "H5", "https://app.example.test");
            Assertions.assertTrue(url.contains("gn_999"));

            List<ThirdGameCatalogItem> catalog = adapter.syncGames(ctx);
            Assertions.assertFalse(catalog.isEmpty(), code + " dryRun syncGames should return samples");

            List<ThirdGameOrderItem> orders = adapter.pullOrders(ctx, now.minusMinutes(10), now, "");
            Assertions.assertEquals(1, orders.size());
            Assertions.assertEquals("WIN", orders.get(0).getOutcome());
        }
    }

    @Test
    void shouldRunAdminEndpointsPullOrdersCursorAndTransfersInDryRun() throws Exception {
        String adminToken = loginAdmin();

        // 注册测试玩家并加款 500
        MvcResult regRes = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", "spec41player",
                                "password", "Player@123",
                                "nickname", "Spec41玩家"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long userId = readData(regRes).get("userId").asLong();

        mockMvc.perform(post("/api/v1/admin/finance/manual-adjust")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", userId,
                                "adjustType", "ADD",
                                "amount", "500.00",
                                "remark", "Spec41测试加款"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 备份 JILI 原配置并切换为 dryRun
        GameProvider jili = providerMapper.selectOne(
                new LambdaQueryWrapper<GameProvider>().eq(GameProvider::getProviderCode, "JILI")
        );
        Assertions.assertNotNull(jili);
        String origExt = jili.getExtConfig();
        try {
            jili.setExtConfig(objectMapper.writeValueAsString(Map.of(
                    "dryRun", true,
                    "memberPrefix", "gn_",
                    "dryRunBalance", "123.4500",
                    "dryRunOrders", List.of(
                            Map.of(
                                    "roundOrderNo", "SPEC41_JILI_R1",
                                    "userId", userId,
                                    "gameCode", "1",
                                    "betAmount", "20.00",
                                    "winAmount", "50.00"
                            ),
                            Map.of(
                                    "roundOrderNo", "SPEC41_JILI_R2",
                                    "userId", userId,
                                    "gameCode", "51",
                                    "betAmount", "15.00",
                                    "winAmount", "0.00"
                            )
                    )
            )));
            providerMapper.updateById(jili);

            // 1. 测试连通性接口
            mockMvc.perform(post("/api/v1/admin/game/providers/JILI/test-connection")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.ok").value(true))
                    .andExpect(jsonPath("$.data.connected").value(true))
                    .andExpect(jsonPath("$.data.providerCode").value("JILI"));

            // 2. 同步游戏目录接口
            mockMvc.perform(post("/api/v1/admin/game/providers/JILI/sync-games")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.providerCode").value("JILI"))
                    .andExpect(jsonPath("$.data.syncedCount").value(3));

            Long catalogCount = catalogMapper.selectCount(
                    new LambdaQueryWrapper<GameThirdCatalog>().eq(GameThirdCatalog::getProviderCode, "JILI")
                            .eq(GameThirdCatalog::getGameCode, "JILI_119")
            );
            Assertions.assertEquals(1L, catalogCount);

            // 3. 拉取注单接口（含幂等与游标更新）
            String endIso = "2026-12-29T10:00:00";
            mockMvc.perform(post("/api/v1/admin/game/providers/JILI/pull-orders")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "startTime", "2026-12-29T09:00:00",
                                    "endTime", endIso
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.pulledCount").value(2))
                    .andExpect(jsonPath("$.data.settledCount").value(2));

            Assertions.assertNotNull(roundMapper.selectOne(
                    new LambdaQueryWrapper<GameThirdRound>().eq(GameThirdRound::getRoundOrderNo, "SPEC41_JILI_R1")
            ));
            Assertions.assertNotNull(roundMapper.selectOne(
                    new LambdaQueryWrapper<GameThirdRound>().eq(GameThirdRound::getRoundOrderNo, "SPEC41_JILI_R2")
            ));

            GameThirdPullCursor cursor = pullCursorMapper.selectOne(
                    new LambdaQueryWrapper<GameThirdPullCursor>().eq(GameThirdPullCursor::getProviderCode, "JILI")
            );
            Assertions.assertNotNull(cursor);
            Assertions.assertEquals(GameThirdPullCursor.STATUS_OK, cursor.getStatus());
            Assertions.assertNotNull(cursor.getLastPullTime());

            // 重复拉单幂等校验
            mockMvc.perform(post("/api/v1/admin/game/providers/JILI/pull-orders")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.pulledCount").value(2))
                    .andExpect(jsonPath("$.data.settledCount").value(0));

            // 4. Transfer 上下分联动本地钱包 & game_third_wallet_balance & game_third_transfer_order
            BigDecimal beforeWallet = walletQueryApi.batchGetWallets(List.of(userId)).get(userId).getBalance();
            TransferResult inRes = orchestrator.transferIn("JILI", userId, new BigDecimal("100.00"), "SPEC41_TRIN_1");
            Assertions.assertTrue(inRes.isSuccess());
            Assertions.assertEquals(0, beforeWallet.subtract(new BigDecimal("100.00"))
                    .compareTo(walletQueryApi.batchGetWallets(List.of(userId)).get(userId).getBalance()));

            GameThirdTransferOrder inOrder = transferOrderMapper.selectOne(
                    new LambdaQueryWrapper<GameThirdTransferOrder>().eq(GameThirdTransferOrder::getOrderNo, "SPEC41_TRIN_1")
            );
            Assertions.assertNotNull(inOrder);
            Assertions.assertEquals(GameThirdTransferOrder.STATUS_SUCCESS, inOrder.getStatus());

            GameThirdWalletBalance thirdBal = walletBalanceMapper.selectOne(
                    new LambdaQueryWrapper<GameThirdWalletBalance>()
                            .eq(GameThirdWalletBalance::getUserId, userId)
                            .eq(GameThirdWalletBalance::getProviderCode, "JILI")
            );
            Assertions.assertNotNull(thirdBal);
            Assertions.assertEquals(0, new BigDecimal("100.0000").compareTo(thirdBal.getBalance()));

            TransferResult outRes = orchestrator.transferOut("JILI", userId, new BigDecimal("40.00"), "SPEC41_TROUT_1");
            Assertions.assertTrue(outRes.isSuccess());
            Assertions.assertEquals(0, beforeWallet.subtract(new BigDecimal("60.00"))
                    .compareTo(walletQueryApi.batchGetWallets(List.of(userId)).get(userId).getBalance()));

            GameThirdWalletBalance thirdBalAfter = walletBalanceMapper.selectOne(
                    new LambdaQueryWrapper<GameThirdWalletBalance>()
                            .eq(GameThirdWalletBalance::getUserId, userId)
                            .eq(GameThirdWalletBalance::getProviderCode, "JILI")
            );
            Assertions.assertEquals(0, new BigDecimal("60.0000").compareTo(thirdBalAfter.getBalance()));
        } finally {
            jili.setExtConfig(origExt);
            providerMapper.updateById(jili);
        }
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
