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
import com.gamenext.game.gateway.transfer.TransferConnectionResult;
import com.gamenext.game.gateway.transfer.TransferContext;
import com.gamenext.game.gateway.transfer.TransferGameAdapter;
import com.gamenext.game.gateway.transfer.TransferGameOrchestrator;
import com.gamenext.game.gateway.transfer.TransferGameRegistry;
import com.gamenext.game.gateway.transfer.TransferResult;
import com.gamenext.game.gateway.transfer.batch3.BetbyTransferAdapter;
import com.gamenext.game.gateway.transfer.batch3.MpChessTransferAdapter;
import com.gamenext.game.gateway.transfer.batch3.PlayStarTransferAdapter;
import com.gamenext.game.gateway.transfer.batch3.TbTransferAdapter;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec43ThirdGameBatch3IntegrationTest {

    private static final List<String> BATCH3_CODES = List.of(
            "BTI", "BETBY", "SB", "SV388", "PLAYSTAR", "TB", "MP_CHESS", "WICKEST9"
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
    void shouldRegisterAllEightAdaptersAndVerifyCryptoSigning() {
        for (String code : BATCH3_CODES) {
            TransferGameAdapter adapter = registry.getAdapter(code);
            Assertions.assertNotNull(adapter, "Missing adapter: " + code);
            Assertions.assertEquals(code, adapter.providerCode());
        }

        // BETBY: TreeMap 字典序拼接 + secretKey -> MD5 小写十六进制
        Map<String, Object> betbyParams = new LinkedHashMap<>();
        betbyParams.put("playerId", "gn_101");
        betbyParams.put("brandId", 9001L);
        betbyParams.put("amount", "10.5");
        String expectedBetby = AbstractTransferGameAdapter.md5Hex("amount=10.5&brandId=9001&playerId=gn_101test_secret");
        Assertions.assertEquals(expectedBetby, BetbyTransferAdapter.computeHash(betbyParams, "test_secret"));

        // TB: TreeMap 字典序拼接（跳过 sign） + "&apikey=" + apiKey -> MD5 大写十六进制
        Map<String, Object> tbParams = new LinkedHashMap<>();
        tbParams.put("pid", "DEMO");
        tbParams.put("ver", "2.0.0");
        tbParams.put("method", "BALANCE");
        tbParams.put("sign", "SHOULD_BE_IGNORED");
        String expectedTb = AbstractTransferGameAdapter
                .md5Hex("method=BALANCE&pid=DEMO&ver=2.0.0&apikey=tb_test_key")
                .toUpperCase(Locale.ROOT);
        Assertions.assertEquals(expectedTb, TbTransferAdapter.computeSign(tbParams, "tb_test_key"));

        // PlayStar: AES/CBC/PKCS5Padding + 16 字节随机 IV 前置往返一致性
        byte[] randomKey = new byte[32];
        new SecureRandom().nextBytes(randomKey);
        String base64Key = Base64.getEncoder().encodeToString(randomKey);
        String token1 = PlayStarTransferAdapter.encryptAccessToken("gn_888", base64Key);
        String token2 = PlayStarTransferAdapter.encryptAccessToken("gn_888", base64Key);
        Assertions.assertNotEquals(token1, token2, "随机 IV 应保证每次密文不同");
        Assertions.assertEquals("gn_888", PlayStarTransferAdapter.decryptAccessToken(token1, base64Key));
        Assertions.assertEquals("gn_888", PlayStarTransferAdapter.decryptAccessToken(token2, base64Key));

        // MP_CHESS: AES/ECB/PKCS5Padding + Base64 往返一致性 & MD5(agentId+ts+md5Key)
        String mpPlain = "s=7&account=gn_666";
        String mpKey = "1234567890abcdef";
        String mpCipher = MpChessTransferAdapter.encryptParam(mpPlain, mpKey);
        Assertions.assertEquals(mpPlain, MpChessTransferAdapter.decryptParam(mpCipher, mpKey));
        Assertions.assertEquals(
                AbstractTransferGameAdapter.md5Hex("AG011700000000000secret_md5"),
                MpChessTransferAdapter.computeKey("AG01", 1700000000000L, "secret_md5")
        );
    }

    @Test
    void shouldContainZeroHardcodedSecretsInBatch3Sources() throws Exception {
        // 用分段拼接避免测试类自身包含敏感字面量
        List<String> forbidden = List.of(
                "3yxVkDgnDEkk27zZapd" + "37hwdgmY8HGTp/KTj5JLkljI=",
                "7861FDD56BCD4C77" + "A74393BEEE9C1398",
                "E6ABF30ECF5540FD" + "B65AC7386377AD89",
                "87F5E9F3BA234A9E" + "A58444DF1D67299B",
                "tsdc.tbgamingapi" + ".com",
                "dc.topbetgame" + ".com",
                "wkVwQ8sMVr" + "252EA9"
        );
        Path dir = Path.of("..", "module-game", "src", "main", "java", "com", "gamenext", "game", "gateway", "transfer", "batch3");
        if (!Files.exists(dir)) {
            dir = Path.of("module-game", "src", "main", "java", "com", "gamenext", "game", "gateway", "transfer", "batch3");
        }
        Assertions.assertTrue(Files.isDirectory(dir), "batch3 directory should exist: " + dir.toAbsolutePath());
        try (Stream<Path> files = Files.list(dir)) {
            List<Path> javaFiles = files.filter(p -> p.toString().endsWith(".java")).toList();
            Assertions.assertEquals(8, javaFiles.size());
            for (Path file : javaFiles) {
                String content = Files.readString(file, StandardCharsets.UTF_8);
                for (String token : forbidden) {
                    Assertions.assertFalse(content.contains(token),
                            file.getFileName() + " contains forbidden hardcoded literal");
                }
            }
        }
    }

    @Test
    void shouldSupportDryRunOperationsAcrossAllEightBatch3Adapters() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        for (String code : BATCH3_CODES) {
            GameProvider provider = new GameProvider();
            provider.setProviderCode(code);
            provider.setApiGateway("https://dryrun.example.test");
            provider.setCurrency("BRL");
            provider.setLang("en");
            provider.setExtConfig("{\"dryRun\":true,\"memberPrefix\":\"gn_\",\"dryRunBalance\":\"66.2500\","
                    + "\"proxy\":\"127.0.0.1:8080:u:p\","
                    + "\"dryRunOrders\":[{\"roundOrderNo\":\"DRY_" + code + "_1\",\"userId\":777,\"gameCode\":\"DEMO\",\"betAmount\":\"12.00\",\"winAmount\":\"30.00\"}]}");

            TransferContext ctx = TransferContext.from(provider, objectMapper);
            Assertions.assertTrue(ctx.isDryRun());
            Assertions.assertNotNull(ctx.getProxySpec());
            Assertions.assertEquals("gn_777", ctx.resolvePlayerId(777L));

            TransferGameAdapter adapter = registry.getAdapter(code);
            TransferConnectionResult conn = adapter.testConnection(ctx);
            Assertions.assertTrue(conn.isConnected(), code + " dryRun testConnection failed");
            Assertions.assertTrue(adapter.registerPlayer(ctx, 777L));
            Assertions.assertEquals(0, new BigDecimal("66.2500").compareTo(adapter.getBalance(ctx, 777L)));

            TransferResult dep = adapter.deposit(ctx, 777L, new BigDecimal("40.00"), "ORD_B3_IN_" + code);
            Assertions.assertTrue(dep.isSuccess());
            Assertions.assertEquals(TransferResult.STATUS_SUCCESS, dep.getStatus());

            TransferResult wd = adapter.withdraw(ctx, 777L, new BigDecimal("15.00"), "ORD_B3_OUT_" + code);
            Assertions.assertTrue(wd.isSuccess());

            TransferResult chk = adapter.checkTransfer(ctx, 777L, "ORD_B3_IN_" + code);
            Assertions.assertTrue(chk.isSuccess());

            String url = adapter.launchGame(ctx, 777L, code + "_1", "REAL", "H5", "https://app.example.test");
            Assertions.assertTrue(url.contains("gn_777"), code + " launchGame URL missing playerId");

            List<ThirdGameCatalogItem> catalog = adapter.syncGames(ctx);
            Assertions.assertFalse(catalog.isEmpty(), code + " dryRun syncGames should return samples");

            List<ThirdGameOrderItem> orders = adapter.pullOrders(ctx, now.minusMinutes(10), now, "");
            Assertions.assertEquals(1, orders.size());
            Assertions.assertEquals("WIN", orders.get(0).getOutcome());
        }
    }

    @Test
    void shouldRunAdminEndpointsPullOrdersAndTransfersInDryRun() throws Exception {
        String adminToken = loginAdmin();

        MvcResult regRes = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", "spec43player",
                                "password", "Player@123",
                                "nickname", "Spec43玩家"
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
                                "remark", "Spec43测试加款"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 全部 8 家元数据均应已在库中（V37 预置）
        for (String code : BATCH3_CODES) {
            GameProvider p = providerMapper.selectOne(
                    new LambdaQueryWrapper<GameProvider>().eq(GameProvider::getProviderCode, code)
            );
            Assertions.assertNotNull(p, "game_provider seed missing for " + code);
        }

        GameProvider playStar = providerMapper.selectOne(
                new LambdaQueryWrapper<GameProvider>().eq(GameProvider::getProviderCode, "PLAYSTAR")
        );
        String origExt = playStar.getExtConfig();
        try {
            playStar.setExtConfig(objectMapper.writeValueAsString(Map.of(
                    "dryRun", true,
                    "memberPrefix", "gn_",
                    "dryRunBalance", "95.0000",
                    "dryRunOrders", List.of(
                            Map.of(
                                    "roundOrderNo", "SPEC43_PS_R1",
                                    "userId", userId,
                                    "gameCode", "PSS-ON-00001",
                                    "betAmount", "25.00",
                                    "winAmount", "60.00"
                            )
                    )
            )));
            providerMapper.updateById(playStar);

            // 1. 连通性测试
            mockMvc.perform(post("/api/v1/admin/game/providers/PLAYSTAR/test-connection")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.connected").value(true))
                    .andExpect(jsonPath("$.data.providerCode").value("PLAYSTAR"));

            // 2. 同步游戏目录
            mockMvc.perform(post("/api/v1/admin/game/providers/PLAYSTAR/sync-games")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.syncedCount").value(3));

            Long catCount = catalogMapper.selectCount(
                    new LambdaQueryWrapper<GameThirdCatalog>()
                            .eq(GameThirdCatalog::getProviderCode, "PLAYSTAR")
                            .eq(GameThirdCatalog::getGameCode, "PLAYSTAR_PSS-ON-00001")
            );
            Assertions.assertEquals(1L, catCount);

            // 3. 拉单 + 幂等 + 游标
            mockMvc.perform(post("/api/v1/admin/game/providers/PLAYSTAR/pull-orders")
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
                    new LambdaQueryWrapper<GameThirdRound>().eq(GameThirdRound::getRoundOrderNo, "SPEC43_PS_R1")
            ));

            GameThirdPullCursor cursor = pullCursorMapper.selectOne(
                    new LambdaQueryWrapper<GameThirdPullCursor>().eq(GameThirdPullCursor::getProviderCode, "PLAYSTAR")
            );
            Assertions.assertNotNull(cursor);
            Assertions.assertEquals(GameThirdPullCursor.STATUS_OK, cursor.getStatus());

            // 重复拉单幂等
            mockMvc.perform(post("/api/v1/admin/game/providers/PLAYSTAR/pull-orders")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.pulledCount").value(1))
                    .andExpect(jsonPath("$.data.settledCount").value(0));

            // 4. Transfer 上下分闭环
            BigDecimal beforeWallet = walletQueryApi.batchGetWallets(List.of(userId)).get(userId).getBalance();
            TransferResult inRes = orchestrator.transferIn("PLAYSTAR", userId, new BigDecimal("80.00"), "SPEC43_TRIN_1");
            Assertions.assertTrue(inRes.isSuccess());
            Assertions.assertEquals(0, beforeWallet.subtract(new BigDecimal("80.00"))
                    .compareTo(walletQueryApi.batchGetWallets(List.of(userId)).get(userId).getBalance()));

            GameThirdTransferOrder inOrder = transferOrderMapper.selectOne(
                    new LambdaQueryWrapper<GameThirdTransferOrder>().eq(GameThirdTransferOrder::getOrderNo, "SPEC43_TRIN_1")
            );
            Assertions.assertNotNull(inOrder);
            Assertions.assertEquals(GameThirdTransferOrder.STATUS_SUCCESS, inOrder.getStatus());

            TransferResult outRes = orchestrator.transferOut("PLAYSTAR", userId, new BigDecimal("30.00"), "SPEC43_TROUT_1");
            Assertions.assertTrue(outRes.isSuccess());
            Assertions.assertEquals(0, beforeWallet.subtract(new BigDecimal("50.00"))
                    .compareTo(walletQueryApi.batchGetWallets(List.of(userId)).get(userId).getBalance()));

            GameThirdWalletBalance thirdBal = walletBalanceMapper.selectOne(
                    new LambdaQueryWrapper<GameThirdWalletBalance>()
                            .eq(GameThirdWalletBalance::getUserId, userId)
                            .eq(GameThirdWalletBalance::getProviderCode, "PLAYSTAR")
            );
            Assertions.assertNotNull(thirdBal);
            Assertions.assertEquals(0, new BigDecimal("50.0000").compareTo(thirdBal.getBalance()));
        } finally {
            playStar.setExtConfig(origExt);
            providerMapper.updateById(playStar);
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
