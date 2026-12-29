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
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec46PromotionHubIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldSupportDomainPoolApkHubAndPromotionEffectReport() throws Exception {
        String adminToken = loginAdmin();
        String suffix = String.valueOf(System.currentTimeMillis() % 100000);
        String channelCode = "ch_p46_" + suffix;

        // 1. 新增域名池记录（H5_MAIN 备用域名与 LANDING 域名）
        String d1Url = "https://a-" + suffix + ".gamenext.example";
        String d2Url = "https://b-" + suffix + ".gamenext.example";
        MvcResult d1Res = mockMvc.perform(post("/api/v1/admin/ops/domains")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "domainUrl", d1Url,
                                "domainType", "H5_MAIN",
                                "channelCode", channelCode,
                                "status", "STANDBY",
                                "isPrimary", 0,
                                "remark", "测试主备A"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long d1Id = readData(d1Res).asLong();

        MvcResult d2Res = mockMvc.perform(post("/api/v1/admin/ops/domains")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "domainUrl", d2Url,
                                "domainType", "H5_MAIN",
                                "channelCode", channelCode,
                                "status", "STANDBY",
                                "isPrimary", 0,
                                "remark", "测试主备B"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long d2Id = readData(d2Res).asLong();

        // 列表查询
        mockMvc.perform(get("/api/v1/admin/ops/domains")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("channelCode", channelCode))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(2));

        // 切换 d1 为主域名，再切换 d2 为主域名，验证 d1 自动降级为 STANDBY 且 isPrimary=0
        mockMvc.perform(post("/api/v1/admin/ops/domains/" + d1Id + "/switch-primary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.isPrimary").value(1))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        mockMvc.perform(post("/api/v1/admin/ops/domains/" + d2Id + "/switch-primary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.isPrimary").value(1))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        Integer d1Primary = jdbcTemplate.queryForObject(
                "SELECT is_primary FROM ops_domain_pool WHERE id = ?", Integer.class, d1Id);
        String d1Status = jdbcTemplate.queryForObject(
                "SELECT status FROM ops_domain_pool WHERE id = ?", String.class, d1Id);
        Assertions.assertEquals(0, d1Primary);
        Assertions.assertEquals("STANDBY", d1Status);

        // 健康检测（*.example 安全模拟通过，不发起外网请求）
        mockMvc.perform(post("/api/v1/admin/ops/domains/" + d2Id + "/check")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.ok").value(true))
                .andExpect(jsonPath("$.data.lastCheckOk").value(1))
                .andExpect(jsonPath("$.data.status").value("MOCK_OK"));

        // 免登录 H5 查询当前有效主域名
        mockMvc.perform(get("/api/v1/h5/public/active-domain")
                        .param("domainType", "H5_MAIN")
                        .param("channelCode", channelCode))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.domainUrl").value(d2Url));

        // 2. 新增渠道与 APK 分包，测试免登录查询与下载计数原子 +1
        mockMvc.perform(post("/api/v1/admin/ops/channels")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "channelCode", channelCode,
                                "channelName", "Spec46测试渠道",
                                "domainUrl", d2Url,
                                "adCost", 100.00,
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult apkRes = mockMvc.perform(post("/api/v1/admin/ops/app-downloads")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "channelCode", channelCode,
                                "platform", "ANDROID",
                                "versionName", "1.2.3",
                                "downloadUrl", "https://cdn.gamenext.example/apk/" + channelCode + ".apk",
                                "forceUpdate", 0,
                                "releaseNotes", "测试渠道包",
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long apkId = readData(apkRes).asLong();

        mockMvc.perform(get("/api/v1/h5/public/app-download")
                        .param("channelCode", channelCode)
                        .param("platform", "ANDROID"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(apkId))
                .andExpect(jsonPath("$.data.versionName").value("1.2.3"));

        mockMvc.perform(post("/api/v1/h5/public/app-download/" + apkId + "/track"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.downloadCount").value(1));

        mockMvc.perform(post("/api/v1/h5/public/app-download/" + apkId + "/track"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.downloadCount").value(2));

        // 3. 构造渠道注册、首充/复充及提现数据，验证推广效果转化报表
        String acc1 = "p46_u1_" + suffix;
        String acc2 = "p46_u2_" + suffix;
        registerH5User(acc1, channelCode);
        registerH5User(acc2, channelCode);

        Long u1Id = jdbcTemplate.queryForObject("SELECT id FROM member_user WHERE account = ?", Long.class, acc1);
        Long u2Id = jdbcTemplate.queryForObject("SELECT id FROM member_user WHERE account = ?", Long.class, acc2);

        // u1 首充 100，复充 50；u2 首充 200；u1 提现 80
        jdbcTemplate.update(
                "INSERT INTO finance_recharge_order (order_no, user_id, amount, channel_name, status, create_time) " +
                        "VALUES (?, ?, 100.0000, 'TEST', 1, CURRENT_TIMESTAMP)",
                "R46_1_" + suffix, u1Id);
        jdbcTemplate.update(
                "INSERT INTO finance_recharge_order (order_no, user_id, amount, channel_name, status, create_time) " +
                        "VALUES (?, ?, 50.0000, 'TEST', 1, CURRENT_TIMESTAMP)",
                "R46_2_" + suffix, u1Id);
        jdbcTemplate.update(
                "INSERT INTO finance_recharge_order (order_no, user_id, amount, channel_name, status, create_time) " +
                        "VALUES (?, ?, 200.0000, 'TEST', 1, CURRENT_TIMESTAMP)",
                "R46_3_" + suffix, u2Id);
        jdbcTemplate.update(
                "INSERT INTO finance_withdraw_order (order_no, user_id, bank_card_id, bank_snapshot_json, amount, status, create_time) " +
                        "VALUES (?, ?, 0, '{}', 80.0000, 1, CURRENT_TIMESTAMP)",
                "W46_1_" + suffix, u1Id);

        MvcResult effectRes = mockMvc.perform(get("/api/v1/admin/ops/promotion-effect")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("channelCode", channelCode))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();

        JsonNode arr = readData(effectRes);
        Assertions.assertEquals(1, arr.size());
        JsonNode row = arr.get(0);
        Assertions.assertEquals(channelCode, row.get("channelCode").asText());
        Assertions.assertEquals(2L, row.get("downloadCount").asLong());
        Assertions.assertEquals(2L, row.get("registerCount").asLong());
        Assertions.assertEquals(2L, row.get("firstRechargeUsers").asLong());
        Assertions.assertEquals(0, new BigDecimal("300.00").compareTo(row.get("firstRechargeAmount").decimalValue()));
        Assertions.assertEquals(1L, row.get("repeatRechargeUsers").asLong());
        Assertions.assertEquals(0, new BigDecimal("50.00").compareTo(row.get("repeatRechargeAmount").decimalValue()));
        Assertions.assertEquals(0, new BigDecimal("350.00").compareTo(row.get("totalRechargeAmount").decimalValue()));
        Assertions.assertEquals(0, new BigDecimal("80.00").compareTo(row.get("withdrawTotal").decimalValue()));
        Assertions.assertEquals(0, new BigDecimal("270.00").compareTo(row.get("netProfit").decimalValue()));

        // 4. 删除 APK 与域名记录
        mockMvc.perform(delete("/api/v1/admin/ops/app-downloads/" + apkId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(delete("/api/v1/admin/ops/domains/" + d1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(delete("/api/v1/admin/ops/domains/" + d2Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    private void registerH5User(String account, String channelCode) throws Exception {
        mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "password", "Pass@1234",
                                "nickname", account,
                                "channelCode", channelCode
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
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
