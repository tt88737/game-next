package com.gamenext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.event.GameWinSettledEvent;
import com.gamenext.common.web.ClientIpResolver;
import com.gamenext.finance.service.FinanceOrderTimeoutScheduler;
import com.gamenext.finance.service.SafeService;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec33SecurityClosureIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ClientIpResolver clientIpResolver;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private SafeService safeService;

    @Autowired
    private FinanceOrderTimeoutScheduler timeoutScheduler;

    @Test
    void shouldVerifyClientIpResolverTrustedProxyAndSeamlessRejectEmptySecret() throws Exception {
        // 1. 可信代理与不可信代理 IP 解析
        MockHttpServletRequest untrustedReq = new MockHttpServletRequest();
        untrustedReq.setRemoteAddr("203.0.113.5");
        untrustedReq.addHeader("X-Forwarded-For", "198.51.100.99");
        untrustedReq.addHeader("X-Real-IP", "198.51.100.88");
        Assertions.assertEquals("203.0.113.5", clientIpResolver.resolve(untrustedReq));

        MockHttpServletRequest trustedReq = new MockHttpServletRequest();
        trustedReq.setRemoteAddr("127.0.0.1");
        // 未配置的代理节点 10.0.0.1 位于最右端，从右向左防伪造解析不会盲信其左侧伪造段
        trustedReq.addHeader("X-Forwarded-For", "198.51.100.99, 10.0.0.1");
        Assertions.assertEquals("10.0.0.1", clientIpResolver.resolve(trustedReq));

        MockHttpServletRequest realIpReq = new MockHttpServletRequest();
        realIpReq.setRemoteAddr("127.0.0.1");
        realIpReq.addHeader("X-Forwarded-For", "1.2.3.4, 198.51.100.99");
        realIpReq.addHeader("X-Real-IP", "198.51.100.88");
        Assertions.assertEquals("198.51.100.88", clientIpResolver.resolve(realIpReq));

        // 2. 三方无缝钱包无密钥回调必须被拒绝
        String adminToken = loginAdmin("admin", "Admin@123");
        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);
        String providerCode = "NOSEC_" + suffix;

        mockMvc.perform(post("/api/v1/admin/game/providers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "providerCode", providerCode,
                                "providerName", "NoSecretProvider",
                                "apiGateway", "https://nosec.local",
                                "merchantCode", "MCH_" + suffix,
                                "feeRate", new BigDecimal("0.1000"),
                                "sortOrder", 10,
                                "status", 1,
                                "walletMode", "SEAMLESS"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult cbRes = mockMvc.perform(post("/api/v1/callback/game/" + providerCode + "/balance")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":1}"))
                .andExpect(status().isOk())
                .andReturn();
        Assertions.assertNotEquals(0, objectMapper.readTree(cbRes.getResponse().getContentAsString()).get("code").asInt());
    }

    @Test
    void shouldEnforceRbacAndValidationAndTimeoutSchedulers() throws Exception {
        String adminToken = loginAdmin("admin", "Admin@123");
        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);

        // 1. 创建一个仅拥有 dashboard:view 权限的角色与管理员
        MvcResult roleRes = mockMvc.perform(post("/api/v1/admin/system/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roleCode", "RBAC_VIEW_" + suffix,
                                "roleName", "RbacOnlyView_" + suffix,
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long limitedRoleId = readData(roleRes).asLong();

        mockMvc.perform(put("/api/v1/admin/system/roles/" + limitedRoleId + "/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("menuIds", java.util.List.of(1)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        String limitedAdmin = "sec33_adm_" + suffix;
        mockMvc.perform(post("/api/v1/admin/system/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", limitedAdmin,
                                "password", "Admin@123",
                                "nickname", "LimitedAdmin",
                                "roleIds", java.util.List.of(limitedRoleId),
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        String limitedToken = loginAdmin(limitedAdmin, "Admin@123");

        // 越权访问各模块接口应返回 403
        mockMvc.perform(get("/api/v1/admin/safe/records").header(HttpHeaders.AUTHORIZATION, "Bearer " + limitedToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/mall/products").header(HttpHeaders.AUTHORIZATION, "Bearer " + limitedToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/ops/notices").header(HttpHeaders.AUTHORIZATION, "Bearer " + limitedToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/activity/check-in/records").header(HttpHeaders.AUTHORIZATION, "Bearer " + limitedToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/finance/recharge/page").header(HttpHeaders.AUTHORIZATION, "Bearer " + limitedToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/game/lottery/issues").header(HttpHeaders.AUTHORIZATION, "Bearer " + limitedToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/growth/vip/configs").header(HttpHeaders.AUTHORIZATION, "Bearer " + limitedToken))
                .andExpect(status().isForbidden());

        // 2. 锦标赛负奖池校验拦截
        mockMvc.perform(post("/api/v1/admin/activity/championship/create")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "InvalidPool",
                                "startTime", "2026-01-01T00:00:00",
                                "endTime", "2027-01-01T00:00:00",
                                "prizePool", new BigDecimal("-10.00")
                        ))))
                .andExpect(status().isBadRequest());

        // 3. 定时关单与锁单超时释放
        LocalDateTime expiredTime = LocalDateTime.now(ZoneOffset.UTC).minusHours(2);
        String expiredRechargeNo = "RC_EXP_" + suffix;
        jdbcTemplate.update(
                "INSERT INTO finance_recharge_order (order_no, user_id, amount, channel_name, status, expire_time, create_time) " +
                        "VALUES (?, 1, 100.0000, 'PIX', 0, ?, ?)",
                expiredRechargeNo, Timestamp.valueOf(expiredTime), Timestamp.valueOf(expiredTime));

        String expiredWithdrawNo = "WD_EXP_" + suffix;
        jdbcTemplate.update(
                "INSERT INTO finance_withdraw_order (order_no, user_id, bank_card_id, bank_snapshot_json, amount, fee_amount, actual_amount, status, lock_admin_id, lock_admin_name, locked_at, create_time) " +
                        "VALUES (?, 1, 1, '{}', 100.0000, 0, 100.0000, 0, 1, 'admin', ?, ?)",
                expiredWithdrawNo, Timestamp.valueOf(expiredTime), Timestamp.valueOf(expiredTime));

        timeoutScheduler.tick();

        Integer rcStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM finance_recharge_order WHERE order_no = ?", Integer.class, expiredRechargeNo);
        Assertions.assertEquals(3, rcStatus);

        Long lockAdminId = jdbcTemplate.queryForObject(
                "SELECT lock_admin_id FROM finance_withdraw_order WHERE order_no = ?", Long.class, expiredWithdrawNo);
        Assertions.assertNull(lockAdminId);
    }

    @Test
    void shouldCloseSuperJackpotWorkOrderSlaAndH5NewApis() throws Exception {
        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);
        String account = "s33_h5_" + suffix;
        JsonNode regData = registerH5(account, "Pass@123456");
        long userId = regData.get("userId").asLong();
        String h5Token = regData.get("token").asText();

        // 1. SuperJackpot 真实闭环（发布 GameWinSettledEvent -> 自动写入 CLAIMABLE + 幂等）
        String orderNo = "ORD_SJ_" + suffix;
        transactionTemplate.executeWithoutResult(status ->
                eventPublisher.publishEvent(new GameWinSettledEvent(
                        orderNo,
                        userId,
                        "FORTUNE_TIGER",
                        new BigDecimal("100.00"),
                        new BigDecimal("5000.00")
                ))
        );

        Integer sjCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM act_super_jackpot WHERE source_order_no = ? AND user_id = ? AND status = 'CLAIMABLE'",
                Integer.class, orderNo, userId);
        Assertions.assertEquals(1, sjCount);

        // 2. 工单 SLA 闭环
        MvcResult woRes = mockMvc.perform(post("/api/v1/h5/ops/work-orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "category", "充值未到账",
                                "categoryCode", "RECHARGE_UTR",
                                "content", "UTR 掉单咨询 " + suffix
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.categoryCode").value("RECHARGE_UTR"))
                .andExpect(jsonPath("$.data.slaDeadline").isNotEmpty())
                .andExpect(jsonPath("$.data.replyContent").isNotEmpty())
                .andReturn();
        Assertions.assertTrue(readData(woRes).get("slaDeadline").asText().length() > 10);

        // 3. H5 TRX_WINGO 走势返回 blockHeight & blockHash
        mockMvc.perform(get("/api/v1/h5/game/lottery/current")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .param("roomCode", "401"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/h5/game/lottery/history")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .param("roomCode", "401")
                        .param("pageNo", "1")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records[0].blockHeight").isNumber())
                .andExpect(jsonPath("$.data.records[0].blockHash").isNotEmpty());

        // 4. H5 自助 UTR 补单提交与查询
        String utrNo = "UTR33" + suffix;
        mockMvc.perform(post("/api/v1/h5/ops/replenishments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "utrNo", utrNo,
                                "channelCode", "PIX",
                                "amount", new BigDecimal("150.00"),
                                "rechargeOrderNo", "RC33" + suffix
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.utrNo").value(utrNo))
                .andExpect(jsonPath("$.data.userId").value(userId))
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        mockMvc.perform(get("/api/v1/h5/ops/replenishments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .param("pageNo", "1")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].utrNo").value(utrNo));
    }

    private String loginAdmin(String username, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res).get("token").asText();
    }

    private JsonNode registerH5(String account, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res);
    }

    private JsonNode readData(MvcResult res) throws Exception {
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
    }
}
