package com.gamenext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.finance.entity.FinanceWithdrawOrder;
import com.gamenext.finance.mapper.FinanceWithdrawOrderMapper;
import com.gamenext.system.dto.SysConfigCreateReq;
import com.gamenext.system.dto.SysConfigUpdateReq;
import com.gamenext.system.service.SysConfigService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec51Batch3Wave1IntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SysConfigService sysConfigService;

    @Autowired
    private FinanceWithdrawOrderMapper withdrawOrderMapper;

    @Test
    void testD01AppInstallBonusRiskControls() throws Exception {
        String suffix = String.valueOf(System.nanoTime() % 1_000_000);
        String sharedIp = "198.51.100." + (10 + (int) (Math.abs(System.nanoTime()) % 200));

        // 强制保证默认开关状态
        jdbcTemplate.update("UPDATE sys_config SET config_value = '1' WHERE config_key = 'app_install_bonus_require_client_mode'");
        jdbcTemplate.update("UPDATE sys_config SET config_value = '0' WHERE config_key = 'app_install_bonus_require_first_recharge'");

        String token1 = registerAndGetToken("s51_u1_" + suffix);
        String token2 = registerAndGetToken("s51_u2_" + suffix);
        String token3 = registerAndGetToken("s51_u3_" + suffix);
        String token4 = registerAndGetToken("s51_u4_" + suffix);
        String tokenFirstRecharge = registerAndGetToken("s51_u5_" + suffix);

        // 1. 缺 X-Client-Mode -> 40001
        mockMvc.perform(post("/api/v1/h5/activity/app-install-bonus/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token1)
                        .header("X-Device-Fp", "fp-s51-a-" + suffix)
                        .header("X-Forwarded-For", sharedIp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ErrorCode.PARAM_ERROR.getCode()));

        // 2. 非法 X-Client-Mode -> 40001
        mockMvc.perform(post("/api/v1/h5/activity/app-install-bonus/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token1)
                        .header("X-Client-Mode", "browser")
                        .header("X-Device-Fp", "fp-s51-a-" + suffix)
                        .header("X-Forwarded-For", sharedIp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ErrorCode.PARAM_ERROR.getCode()));

        // 3. 非法 X-Device-Fp -> 40001
        mockMvc.perform(post("/api/v1/h5/activity/app-install-bonus/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token1)
                        .header("X-Client-Mode", "pwa-standalone")
                        .header("X-Device-Fp", "bad!")
                        .header("X-Forwarded-For", sharedIp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ErrorCode.PARAM_ERROR.getCode()));

        // 4. 合法 PWA 领取成功且写库 device_fp 与 claim_ip
        String fp1 = "fp-s51-1-" + suffix;
        mockMvc.perform(post("/api/v1/h5/activity/app-install-bonus/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token1)
                        .header("X-Client-Mode", "pwa-standalone")
                        .header("X-Device-Fp", fp1)
                        .header("X-Forwarded-For", sharedIp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        Map<String, Object> savedClaim = jdbcTemplate.queryForMap(
                "SELECT device_fp, claim_ip FROM act_reward_claim WHERE act_type = 'APP_INSTALL_BONUS' AND device_fp = ?",
                fp1);
        Assertions.assertEquals(fp1, savedClaim.get("device_fp"));
        Assertions.assertEquals(sharedIp, savedClaim.get("claim_ip"));

        // 5. 同账号重复领取 -> 50001
        mockMvc.perform(post("/api/v1/h5/activity/app-install-bonus/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token1)
                        .header("X-Client-Mode", "pwa-standalone")
                        .header("X-Device-Fp", "fp-s51-1b-" + suffix)
                        .header("X-Forwarded-For", sharedIp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ErrorCode.ORDER_ALREADY_HANDLED.getCode()));

        // 6. 同设备跨账号领取 -> 40001
        mockMvc.perform(post("/api/v1/h5/activity/app-install-bonus/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token2)
                        .header("X-Client-Mode", "capacitor-android")
                        .header("X-Device-Fp", fp1)
                        .header("X-Forwarded-For", sharedIp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ErrorCode.PARAM_ERROR.getCode()));

        // 7. 同 IP 前 3 个不同账号成功（第 2、3 个），计数 >= 3 后下一个请求被 40001 拦截
        mockMvc.perform(post("/api/v1/h5/activity/app-install-bonus/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token2)
                        .header("X-Client-Mode", "capacitor-android")
                        .header("X-Device-Fp", "fp-s51-2-" + suffix)
                        .header("X-Forwarded-For", sharedIp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/h5/activity/app-install-bonus/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token3)
                        .header("X-Client-Mode", "capacitor-ios")
                        .header("X-Device-Fp", "fp-s51-3-" + suffix)
                        .header("X-Forwarded-For", sharedIp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/h5/activity/app-install-bonus/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token4)
                        .header("X-Client-Mode", "pwa-standalone")
                        .header("X-Device-Fp", "fp-s51-4-" + suffix)
                        .header("X-Forwarded-For", sharedIp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ErrorCode.PARAM_ERROR.getCode()));

        // 8. 开启首充门槛后，未首充用户被 40001 拦截
        jdbcTemplate.update("UPDATE sys_config SET config_value = '1' WHERE config_key = 'app_install_bonus_require_first_recharge'");
        try {
            mockMvc.perform(post("/api/v1/h5/activity/app-install-bonus/claim")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenFirstRecharge)
                            .header("X-Client-Mode", "pwa-standalone")
                            .header("X-Device-Fp", "fp-s51-5-" + suffix)
                            .header("X-Forwarded-For", "198.51.101.55"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(ErrorCode.PARAM_ERROR.getCode()));
        } finally {
            jdbcTemplate.update("UPDATE sys_config SET config_value = '0' WHERE config_key = 'app_install_bonus_require_first_recharge'");
        }

        // 9. 同设备跨账号并发双花防护：2 个新账号同时用同一 deviceFp 领取，仅 1 成功 1 拦截(40001)
        String raceFp = "fp-s51-race-" + suffix;
        String raceTokenA = registerAndGetToken("s51_rA_" + suffix);
        String raceTokenB = registerAndGetToken("s51_rB_" + suffix);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (String[] pair : new String[][]{
                    {raceTokenA, "198.51.102.11"},
                    {raceTokenB, "198.51.102.12"}
            }) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    MvcResult r = mockMvc.perform(post("/api/v1/h5/activity/app-install-bonus/claim")
                                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + pair[0])
                                    .header("X-Client-Mode", "pwa-standalone")
                                    .header("X-Device-Fp", raceFp)
                                    .header("X-Forwarded-For", pair[1]))
                            .andReturn();
                    return objectMapper.readTree(r.getResponse().getContentAsString()).get("code").asInt();
                }));
            }
            ready.await();
            start.countDown();
            List<Integer> codes = List.of(futures.get(0).get(), futures.get(1).get());
            Assertions.assertEquals(1, codes.stream().filter(c -> c == 0).count(), "并发同设备仅允许 1 次成功: " + codes);
            Assertions.assertEquals(1, codes.stream().filter(c -> c == ErrorCode.PARAM_ERROR.getCode()).count(), "另 1 次应返回 40001: " + codes);
            Integer raceCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM act_reward_claim WHERE device_unique_key = ?",
                    Integer.class, "APP_INSTALL_BONUS:" + raceFp);
            Assertions.assertEquals(1, raceCount);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void testD02LocalPayCardsAndWithdrawSnapshot() throws Exception {
        String adminToken = loginAdmin();
        String suffix = String.valueOf(System.nanoTime() % 1_000_000);
        String account = "s51_pay_" + suffix;
        String token = registerAndGetToken(account);
        Long userId = jdbcTemplate.queryForObject("SELECT id FROM member_user WHERE account = ?", Long.class, account);

        // 先开启全部 6 种提现方式
        mockMvc.perform(put("/api/v1/admin/system/site-config")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "features", Map.of(
                                        "enabledWithdrawTypes",
                                        new String[]{"BANK_CARD", "UPI", "PIX", "GCASH", "PAYMAYA", "USDT_TRC20"}
                                )
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 1. PIX（仅传 walletAccount，验证 cardNo 互填与新字段返回）
        mockMvc.perform(post("/api/v1/h5/finance/bank-cards")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "accountType", "PIX",
                                "bankName", "PIX",
                                "accountName", "Silva",
                                "pixKeyType", "CPF",
                                "taxId", "529.982.247-25",
                                "walletAccount", "52998224725"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 2. UPI / GCASH / PAYMAYA
        mockMvc.perform(post("/api/v1/h5/finance/bank-cards")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "accountType", "UPI",
                                "bankName", "UPI",
                                "accountName", "Amit",
                                "walletAccount", "amit.verma@okaxis",
                                "ifscCode", "SBIN0001234"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/h5/finance/bank-cards")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "accountType", "GCASH",
                                "bankName", "GCash",
                                "accountName", "Juan",
                                "walletAccount", "09171234567"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/h5/finance/bank-cards")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "accountType", "PAYMAYA",
                                "bankName", "PayMaya",
                                "accountName", "Maria",
                                "walletAccount", "+639181234567"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 2b. PIX + PHONE 入库前清洗空格/括号/短横线
        mockMvc.perform(post("/api/v1/h5/finance/bank-cards")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "accountType", "PIX",
                                "bankName", "PIX",
                                "accountName", "SilvaPhone",
                                "pixKeyType", "PHONE",
                                "taxId", "52998224725",
                                "walletAccount", "+55 (11) 98765-4321"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 2c. T5: 长达 90 字符的合法 PIX Email（同时传 cardNo 与 walletAccount，验证 128 字符对齐）
        String longPixEmail = "pix.long." + "a".repeat(69) + "@example.com";
        Assertions.assertEquals(90, longPixEmail.length());
        mockMvc.perform(post("/api/v1/h5/finance/bank-cards")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "accountType", "PIX",
                                "bankName", "PIX",
                                "accountName", "SilvaLongEmail",
                                "pixKeyType", "EMAIL",
                                "taxId", "52998224725",
                                "cardNo", longPixEmail,
                                "walletAccount", longPixEmail
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 验证列表返回了新字段及清洗后的 PIX PHONE 与长 PIX Email
        MvcResult listRes = mockMvc.perform(get("/api/v1/h5/finance/bank-cards")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode cards = readData(listRes);
        boolean foundPix = false;
        boolean foundPixPhone = false;
        boolean foundPixLongEmail = false;
        for (JsonNode c : cards) {
            if ("PIX".equals(c.get("accountType").asText()) && "CPF".equals(c.get("pixKeyType").asText())) {
                foundPix = true;
                Assertions.assertEquals("52998224725", c.get("taxId").asText());
                Assertions.assertEquals("52998224725", c.get("walletAccount").asText());
                Assertions.assertEquals("52998224725", c.get("cardNo").asText());
            }
            if ("PIX".equals(c.get("accountType").asText()) && "PHONE".equals(c.get("pixKeyType").asText())) {
                foundPixPhone = true;
                Assertions.assertEquals("+5511987654321", c.get("walletAccount").asText());
                Assertions.assertEquals("+5511987654321", c.get("cardNo").asText());
            }
            if ("PIX".equals(c.get("accountType").asText()) && "EMAIL".equals(c.get("pixKeyType").asText())) {
                foundPixLongEmail = true;
                Assertions.assertEquals(longPixEmail, c.get("walletAccount").asText());
                Assertions.assertEquals(longPixEmail, c.get("cardNo").asText());
            }
        }
        Assertions.assertTrue(foundPix);
        Assertions.assertTrue(foundPixPhone);
        Assertions.assertTrue(foundPixLongEmail);

        // 3. 关闭 GCASH 后绑卡被 40300 拦截
        mockMvc.perform(put("/api/v1/admin/system/site-config")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "features", Map.of(
                                        "enabledWithdrawTypes", new String[]{"BANK_CARD", "UPI", "PIX", "USDT_TRC20"}
                                )
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/h5/finance/bank-cards")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "accountType", "GCASH",
                                "bankName", "GCash",
                                "accountName", "Juan",
                                "walletAccount", "09171234567"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ErrorCode.FORBIDDEN.getCode()));

        // 4. 验证 WithdrawOrderVO.bankSnapshot 反序列化
        String snapshotJson = objectMapper.writeValueAsString(Map.of(
                "id", 99,
                "userId", userId,
                "bankName", "PIX",
                "accountName", "Silva",
                "cardNo", "52998224725",
                "accountType", "PIX",
                "pixKeyType", "CPF",
                "taxId", "52998224725",
                "walletAccount", "52998224725"
        ));
        FinanceWithdrawOrder order = new FinanceWithdrawOrder();
        order.setOrderNo("WDRS51" + suffix);
        order.setUserId(userId);
        order.setBankCardId(99L);
        order.setBankSnapshotJson(snapshotJson);
        order.setAmount(new BigDecimal("100.0000"));
        order.setFeeAmount(BigDecimal.ZERO);
        order.setActualAmount(new BigDecimal("100.0000"));
        order.setPayoutStatus("NONE");
        order.setPayoutErrorMsg("");
        order.setStatus(FinanceWithdrawOrder.STATUS_PENDING);
        order.setRemark("");
        order.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        withdrawOrderMapper.insert(order);

        MvcResult adminListRes = mockMvc.perform(get("/api/v1/admin/finance/withdraw/page")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("orderNo", order.getOrderNo()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records[0].bankSnapshot.pixKeyType").value("CPF"))
                .andExpect(jsonPath("$.data.records[0].bankSnapshot.taxId").value("52998224725"))
                .andExpect(jsonPath("$.data.records[0].bankSnapshot.walletAccount").value("52998224725"))
                .andReturn();
        JsonNode snapshotNode = readData(adminListRes).get("records").get(0).get("bankSnapshot");
        Assertions.assertNotNull(snapshotNode);
        Assertions.assertEquals("PIX", snapshotNode.get("accountType").asText());
        Assertions.assertEquals("CPF", snapshotNode.get("pixKeyType").asText());
        Assertions.assertEquals("52998224725", snapshotNode.get("taxId").asText());
        Assertions.assertEquals("52998224725", snapshotNode.get("walletAccount").asText());
    }

    @Test
    void testD03DynamicUsdtRateProtectionAndPublicConfig() throws Exception {
        String adminToken = loginAdmin();

        // 1. SysConfigService 拒绝直改受保护汇率键
        SysConfigCreateReq createReq = new SysConfigCreateReq();
        createReq.setConfigKey("site_usdt_exchange_rate");
        createReq.setConfigName("汇率");
        createReq.setConfigValue("8.0");
        createReq.setConfigGroup("general");
        BizException createEx = Assertions.assertThrows(BizException.class,
                () -> sysConfigService.createConfig(createReq));
        Assertions.assertEquals(ErrorCode.FORBIDDEN.getCode(), createEx.getCode());

        Long rateId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_config WHERE config_key = 'site_usdt_exchange_rate'", Long.class);
        SysConfigUpdateReq updateReq = new SysConfigUpdateReq();
        updateReq.setConfigName("汇率");
        updateReq.setConfigValue("8.0");
        updateReq.setConfigGroup("general");
        BizException updateEx = Assertions.assertThrows(BizException.class,
                () -> sysConfigService.updateConfig(rateId, updateReq));
        Assertions.assertEquals(ErrorCode.FORBIDDEN.getCode(), updateEx.getCode());

        // 2. 通过站点配置中心修改合法汇率，再验证公开配置返回
        mockMvc.perform(put("/api/v1/admin/system/site-config")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currency", Map.of("usdtExchangeRate", new BigDecimal("7.38"))
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/h5/public/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.currency.usdtExchangeRate").value(7.38))
                .andExpect(jsonPath("$.data.currency.usdtRateUpdatedAt").isNotEmpty());

        // 3. 越界与超精度被 40001 拦截
        mockMvc.perform(put("/api/v1/admin/system/site-config")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currency", Map.of("usdtExchangeRate", new BigDecimal("7.1234567"))
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ErrorCode.PARAM_ERROR.getCode()));
    }

    private String registerAndGetToken(String account) throws Exception {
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
