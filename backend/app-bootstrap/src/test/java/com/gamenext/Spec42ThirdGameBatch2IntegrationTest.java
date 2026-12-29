package com.gamenext;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.WalletQueryApi;
import com.gamenext.common.exception.BizException;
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
import com.gamenext.game.gateway.transfer.batch2.AgTransferAdapter;
import com.gamenext.game.gateway.transfer.batch2.EzugiTransferAdapter;
import com.gamenext.game.gateway.transfer.batch2.MgTransferAdapter;
import com.gamenext.game.gateway.transfer.batch2.OgTransferAdapter;
import com.gamenext.game.gateway.transfer.batch2.SexyVideoTransferAdapter;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec42ThirdGameBatch2IntegrationTest {

    private static final List<String> BATCH2_CODES = List.of(
            "AG", "MG", "EZUGI", "SEXY_VIDEO", "KING_MIDAS", "OG"
    );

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
    void shouldRegisterAllSixBatch2AdaptersAndVerifyProtocols() {
        for (String code : BATCH2_CODES) {
            TransferGameAdapter adapter = registry.getAdapter(code);
            Assertions.assertNotNull(adapter);
            Assertions.assertEquals(code, adapter.providerCode());
        }

        // 1. AG: /\\\\/ 参数拼接 + DES/ECB/PKCS5Padding 加密解密往返 + MD5 签名
        Map<String, Object> agParams = new LinkedHashMap<>();
        agParams.put("cagent", "TEST_AG");
        agParams.put("loginname", "gn_100");
        agParams.put("method", "gb");
        String agRaw = AgTransferAdapter.buildAgParamString(agParams);
        Assertions.assertEquals("cagent=TEST_AG/\\\\\\\\/loginname=gn_100/\\\\\\\\/method=gb", agRaw);
        String desKey = "12345678";
        String encrypted = AgTransferAdapter.encryptDesBase64(agRaw, desKey);
        Assertions.assertNotEquals(agRaw, encrypted);
        Assertions.assertEquals(agRaw, AgTransferAdapter.decryptDesBase64(encrypted, desKey));
        Assertions.assertEquals(
                AbstractTransferGameAdapter.md5Hex(encrypted + "mockMd5Key"),
                AgTransferAdapter.signBusinessParams(encrypted, "mockMd5Key")
        );
        Assertions.assertEquals(
                AbstractTransferGameAdapter.md5Hex("TEST_AGgn_100gb" + "mockMd5Key"),
                AgTransferAdapter.signOrderParams(agParams, "mockMd5Key")
        );

        // 2. MG: URL 归一化（兼容旧版无协议域名）
        Assertions.assertEquals("https://api.mg.example", MgTransferAdapter.normalizeBaseUrl("api.mg.example/"));
        Assertions.assertEquals("https://api.mg.example", MgTransferAdapter.normalizeBaseUrl("https://api.mg.example///"));

        // 3. EZUGI: 插入顺序拼接 + 前缀 secret 做 SHA-256（顺序敏感）
        Map<String, Object> ez1 = new LinkedHashMap<>();
        ez1.put("b", "2");
        ez1.put("a", "1");
        Map<String, Object> ez2 = new LinkedHashMap<>();
        ez2.put("a", "1");
        ez2.put("b", "2");
        Assertions.assertEquals(
                AbstractTransferGameAdapter.sha256Hex("mockSaltb=2&a=1"),
                EzugiTransferAdapter.computeRequestToken(ez1, "mockSalt")
        );
        Assertions.assertNotEquals(
                EzugiTransferAdapter.computeRequestToken(ez1, "mockSalt"),
                EzugiTransferAdapter.computeRequestToken(ez2, "mockSalt")
        );

        // 4. SEXY_VIDEO: UTC -> UTC+8 ISO-8601 格式化
        LocalDateTime utcTime = LocalDateTime.of(2026, 12, 29, 10, 30, 0);
        Assertions.assertEquals("2026-12-29T18:30:00+08:00", SexyVideoTransferAdapter.formatAwcTimeFrom(utcTime));

        // 5. OG: TreeMap 字典序拼接 + 末尾 privateKey MD5 签名（顺序无关）+ 去尾零
        Map<String, Object> og1 = new LinkedHashMap<>();
        og1.put("z", "last");
        og1.put("a", "first");
        Map<String, Object> og2 = new LinkedHashMap<>();
        og2.put("a", "first");
        og2.put("z", "last");
        Assertions.assertEquals(
                AbstractTransferGameAdapter.md5Hex("a=first&z=lastmockPriv"),
                OgTransferAdapter.computeSignature(og1, "mockPriv")
        );
        Assertions.assertEquals(
                OgTransferAdapter.computeSignature(og1, "mockPriv"),
                OgTransferAdapter.computeSignature(og2, "mockPriv")
        );
        Assertions.assertEquals("100", OgTransferAdapter.stripTrailingZerosDecimal(new BigDecimal("100.0000")).toPlainString());
        Assertions.assertEquals("12.34", OgTransferAdapter.stripTrailingZerosDecimal(new BigDecimal("12.3400")).toPlainString());
    }

    @Test
    void shouldFailFastWithoutHardcodedSecretsWhenNotDryRun() {
        for (String code : BATCH2_CODES) {
            GameProvider emptyProvider = new GameProvider();
            emptyProvider.setProviderCode(code);
            emptyProvider.setApiGateway("https://unconfigured.example.test");
            emptyProvider.setMerchantCode("");
            emptyProvider.setAppId("");
            emptyProvider.setApiSecretEnc("");
            emptyProvider.setCallbackSecretEnc("");
            emptyProvider.setExtConfig("{\"dryRun\":false}");

            TransferContext ctx = TransferContext.from(emptyProvider, objectMapper);
            TransferGameAdapter adapter = registry.getAdapter(code);
            Assertions.assertThrows(BizException.class, () -> adapter.registerPlayer(ctx, 1001L),
                    code + " 在缺少凭据且非 dryRun 时必须快速失败，严禁回退硬编码密钥");
        }
    }

    @Test
    void shouldSupportDryRunOperationsAcrossAllSixBatch2Adapters() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        for (String code : BATCH2_CODES) {
            GameProvider provider = new GameProvider();
            provider.setProviderCode(code);
            provider.setApiGateway("https://dryrun.example.test");
            provider.setCurrency("BRL");
            provider.setLang("en");
            provider.setExtConfig("{\"dryRun\":true,\"memberPrefix\":\"gn_\",\"dryRunBalance\":\"168.5000\","
                    + "\"proxy\":\"127.0.0.1:8080:u:p\","
                    + "\"dryRunOrders\":[{\"roundOrderNo\":\"DRY_" + code + "_1\",\"userId\":888,\"gameCode\":\"LIVE1\",\"betAmount\":\"20.00\",\"winAmount\":\"35.00\"}]}");

            TransferContext ctx = TransferContext.from(provider, objectMapper);
            TransferGameAdapter adapter = registry.getAdapter(code);

            Assertions.assertTrue(adapter.registerPlayer(ctx, 888L));
            Assertions.assertEquals(0, new BigDecimal("168.5000").compareTo(adapter.getBalance(ctx, 888L)));

            TransferResult dep = adapter.deposit(ctx, 888L, new BigDecimal("50.00"), "ORD_IN_" + code);
            Assertions.assertTrue(dep.isSuccess());
            Assertions.assertEquals(TransferResult.STATUS_SUCCESS, dep.getStatus());

            TransferResult wd = adapter.withdraw(ctx, 888L, new BigDecimal("20.00"), "ORD_OUT_" + code);
            Assertions.assertTrue(wd.isSuccess());

            TransferResult chk = adapter.checkTransfer(ctx, 888L, "ORD_IN_" + code);
            Assertions.assertTrue(chk.isSuccess());

            String url = adapter.launchGame(ctx, 888L, code + "_1", "REAL", "H5", "https://app.example.test");
            Assertions.assertTrue(url.contains("gn_888"));

            List<ThirdGameCatalogItem> catalog = adapter.syncGames(ctx);
            Assertions.assertFalse(catalog.isEmpty(), code + " dryRun syncGames 应返回示例目录");

            List<ThirdGameOrderItem> orders = adapter.pullOrders(ctx, now.minusMinutes(10), now, "");
            Assertions.assertEquals(1, orders.size());
            Assertions.assertEquals("WIN", orders.get(0).getOutcome());
        }
    }

    @Test
    void shouldRunAdminEndpointsPullOrdersAndTransfersForAgAndOgInDryRun() throws Exception {
        String adminToken = loginAdmin();

        MvcResult regRes = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", "spec42player",
                                "password", "Player@123",
                                "nickname", "Spec42玩家"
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
                                "remark", "Spec42测试加款"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 测试 AG（合并电子/捕鱼/真人视讯）完整后台闭环
        verifyProviderEndToEnd(adminToken, userId, "AG", 4, "AG_BAC", "SPEC42_AG_R1", "SPEC42_AG_TRIN", "SPEC42_AG_TROUT");
        // 测试 OG（TreeMap MD5 签名）完整后台闭环
        verifyProviderEndToEnd(adminToken, userId, "OG", 3, "OG_BAC_1", "SPEC42_OG_R1", "SPEC42_OG_TRIN", "SPEC42_OG_TROUT");
    }

    private void verifyProviderEndToEnd(String adminToken,
                                        Long userId,
                                        String providerCode,
                                        int expectedCatalogCount,
                                        String expectedCatalogGameCode,
                                        String roundOrderNo,
                                        String transferInOrderNo,
                                        String transferOutOrderNo) throws Exception {
        GameProvider provider = providerMapper.selectOne(
                new LambdaQueryWrapper<GameProvider>().eq(GameProvider::getProviderCode, providerCode)
        );
        Assertions.assertNotNull(provider, "预置厂商必须存在: " + providerCode);
        String origExt = provider.getExtConfig();
        try {
            provider.setExtConfig(objectMapper.writeValueAsString(Map.of(
                    "dryRun", true,
                    "memberPrefix", "gn_",
                    "dryRunBalance", "99.0000",
                    "dryRunOrders", List.of(
                            Map.of(
                                    "roundOrderNo", roundOrderNo,
                                    "userId", userId,
                                    "gameCode", "DEMO_LIVE",
                                    "betAmount", "25.00",
                                    "winAmount", "50.00"
                            )
                    )
            )));
            providerMapper.updateById(provider);

            // 1. 测试连通性
            mockMvc.perform(post("/api/v1/admin/game/providers/" + providerCode + "/test-connection")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.ok").value(true))
                    .andExpect(jsonPath("$.data.providerCode").value(providerCode));

            // 2. 同步目录
            mockMvc.perform(post("/api/v1/admin/game/providers/" + providerCode + "/sync-games")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.providerCode").value(providerCode))
                    .andExpect(jsonPath("$.data.syncedCount").value(expectedCatalogCount));

            Long catCount = catalogMapper.selectCount(
                    new LambdaQueryWrapper<GameThirdCatalog>()
                            .eq(GameThirdCatalog::getProviderCode, providerCode)
                            .eq(GameThirdCatalog::getGameCode, expectedCatalogGameCode)
            );
            Assertions.assertEquals(1L, catCount);

            // 3. 拉单 + 游标更新 + 重复幂等
            mockMvc.perform(post("/api/v1/admin/game/providers/" + providerCode + "/pull-orders")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "startTime", "2026-12-29T09:00:00",
                                    "endTime", "2026-12-29T10:00:00"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.pulledCount").value(1))
                    .andExpect(jsonPath("$.data.settledCount").value(1));

            Assertions.assertNotNull(roundMapper.selectOne(
                    new LambdaQueryWrapper<GameThirdRound>().eq(GameThirdRound::getRoundOrderNo, roundOrderNo)
            ));
            GameThirdPullCursor cursor = pullCursorMapper.selectOne(
                    new LambdaQueryWrapper<GameThirdPullCursor>().eq(GameThirdPullCursor::getProviderCode, providerCode)
            );
            Assertions.assertNotNull(cursor);
            Assertions.assertEquals(GameThirdPullCursor.STATUS_OK, cursor.getStatus());

            mockMvc.perform(post("/api/v1/admin/game/providers/" + providerCode + "/pull-orders")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.pulledCount").value(1))
                    .andExpect(jsonPath("$.data.settledCount").value(0));

            // 4. Transfer 上下分联动
            BigDecimal beforeWallet = walletQueryApi.batchGetWallets(List.of(userId)).get(userId).getBalance();
            TransferResult inRes = orchestrator.transferIn(providerCode, userId, new BigDecimal("80.00"), transferInOrderNo);
            Assertions.assertTrue(inRes.isSuccess());
            Assertions.assertEquals(0, beforeWallet.subtract(new BigDecimal("80.00"))
                    .compareTo(walletQueryApi.batchGetWallets(List.of(userId)).get(userId).getBalance()));

            GameThirdTransferOrder inOrder = transferOrderMapper.selectOne(
                    new LambdaQueryWrapper<GameThirdTransferOrder>().eq(GameThirdTransferOrder::getOrderNo, transferInOrderNo)
            );
            Assertions.assertNotNull(inOrder);
            Assertions.assertEquals(GameThirdTransferOrder.STATUS_SUCCESS, inOrder.getStatus());

            GameThirdWalletBalance thirdBal = walletBalanceMapper.selectOne(
                    new LambdaQueryWrapper<GameThirdWalletBalance>()
                            .eq(GameThirdWalletBalance::getUserId, userId)
                            .eq(GameThirdWalletBalance::getProviderCode, providerCode)
            );
            Assertions.assertNotNull(thirdBal);
            Assertions.assertEquals(0, new BigDecimal("80.0000").compareTo(thirdBal.getBalance()));

            TransferResult outRes = orchestrator.transferOut(providerCode, userId, new BigDecimal("30.00"), transferOutOrderNo);
            Assertions.assertTrue(outRes.isSuccess());
            Assertions.assertEquals(0, beforeWallet.subtract(new BigDecimal("50.00"))
                    .compareTo(walletQueryApi.batchGetWallets(List.of(userId)).get(userId).getBalance()));
        } finally {
            provider.setExtConfig(origExt);
            providerMapper.updateById(provider);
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
