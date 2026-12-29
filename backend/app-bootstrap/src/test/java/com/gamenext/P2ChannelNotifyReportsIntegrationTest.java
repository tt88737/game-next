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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class P2ChannelNotifyReportsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldCoverChannelAttributionNotifyChannelsAndAdvancedReports() throws Exception {
        String adminToken = loginAdmin();
        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);

        // 0. 验证 V18 菜单与按钮权限
        MvcResult treeRes = mockMvc.perform(get("/api/v1/admin/system/menus/tree")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String treeStr = readData(treeRes).toString();
        Assertions.assertTrue(treeStr.contains("ops:channel:list"));
        Assertions.assertTrue(treeStr.contains("ops:channel:save"));
        Assertions.assertTrue(treeStr.contains("system:notify:list"));
        Assertions.assertTrue(treeStr.contains("system:notify:save"));
        Assertions.assertTrue(treeStr.contains("report:advanced:list"));

        // 1. R1 渠道归因 CRUD 与实时 ROI 聚合
        String channelCode = "tt_ad_" + suffix;
        MvcResult createChannelRes = mockMvc.perform(post("/api/v1/admin/ops/channels")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "channelCode", channelCode,
                                "channelName", "TikTok投放",
                                "domainUrl", "https://tt.gamenext.demo",
                                "adCost", new BigDecimal("500.00"),
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long channelId = readData(createChannelRes).asLong();

        // 编辑渠道
        mockMvc.perform(post("/api/v1/admin/ops/channels")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "id", channelId,
                                "channelCode", channelCode,
                                "channelName", "TikTok投放-V2",
                                "domainUrl", "https://tt2.gamenext.demo",
                                "adCost", new BigDecimal("500.00"),
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 注册携带 channelCode 的会员
        String acc = "p2user" + suffix;
        JsonNode regNode = registerWithChannel(acc, "Pass@1234", "P2User", channelCode);
        Long userId = regNode.get("userId").asLong();

        // 登录一次以写入 member_login_log
        loginH5(acc, "Pass@1234");

        // 写入 3 笔已入账充值订单（首充 1000、二充 500、三充 200，合计 1700）
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        jdbcTemplate.update(
                "INSERT INTO finance_recharge_order (order_no, user_id, amount, channel_name, status, create_time) VALUES (?, ?, ?, ?, 1, ?)",
                "P2RC1_" + suffix, userId, new BigDecimal("1000.0000"), "USDT", now.minusMinutes(10)
        );
        jdbcTemplate.update(
                "INSERT INTO finance_recharge_order (order_no, user_id, amount, channel_name, status, create_time) VALUES (?, ?, ?, ?, 1, ?)",
                "P2RC2_" + suffix, userId, new BigDecimal("500.0000"), "USDT", now.minusMinutes(5)
        );
        jdbcTemplate.update(
                "INSERT INTO finance_recharge_order (order_no, user_id, amount, channel_name, status, create_time) VALUES (?, ?, ?, ?, 1, ?)",
                "P2RC3_" + suffix, userId, new BigDecimal("200.0000"), "USDT", now.minusMinutes(1)
        );

        // 查询渠道归因列表（带 keyword 模糊搜索）并验证聚合指标：注册=1，充值=1700，成本=500，ROI=(1700-500)/500*100=240.00
        MvcResult channelsRes = mockMvc.perform(get("/api/v1/admin/ops/channels")
                        .param("keyword", "TikTok投放-V2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        boolean foundChannel = false;
        for (JsonNode item : readData(channelsRes)) {
            if (channelCode.equals(item.get("channelCode").asText())) {
                foundChannel = true;
                Assertions.assertEquals("TikTok投放-V2", item.get("channelName").asText());
                Assertions.assertEquals(1L, item.get("registerCount").asLong());
                Assertions.assertEquals(0, new BigDecimal("1700.00").compareTo(item.get("rechargeTotal").decimalValue()));
                Assertions.assertEquals(0, new BigDecimal("240.00").compareTo(item.get("roiPercent").decimalValue()));
            }
        }
        Assertions.assertTrue(foundChannel);

        // 已有会员绑定该渠道时，不可物理删除
        mockMvc.perform(delete("/api/v1/admin/ops/channels/" + channelId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        // 未绑定会员的渠道可正常删除
        MvcResult tempChRes = mockMvc.perform(post("/api/v1/admin/ops/channels")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "channelCode", "temp_" + suffix,
                                "channelName", "临时渠道",
                                "domainUrl", "https://tmp.gamenext.demo",
                                "adCost", BigDecimal.ZERO,
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long tempChId = readData(tempChRes).asLong();
        mockMvc.perform(delete("/api/v1/admin/ops/channels/" + tempChId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 2. R2 消息通道配置、模拟发送与日志分页
        MvcResult notifyListRes = mockMvc.perform(get("/api/v1/admin/system/notify-channels")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Assertions.assertTrue(readData(notifyListRes).size() >= 3);

        // 新增一个自定义通道并先设为停用，验证不可发送
        String customType = "WEBHOOK_" + suffix;
        MvcResult saveNotifyRes = mockMvc.perform(post("/api/v1/admin/system/notify-channels")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "channelType", customType,
                                "channelName", "Webhook告警",
                                "endpointConfig", "{\"url\":\"https://hook.local\"}",
                                "status", 0
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long notifyId = readData(saveNotifyRes).asLong();

        mockMvc.perform(post("/api/v1/admin/system/notify-channels/test")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "channelType", customType,
                                "target", "ops-room",
                                "content", "测试告警"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        // 启用通道后模拟发送成功
        mockMvc.perform(post("/api/v1/admin/system/notify-channels")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "id", notifyId,
                                "channelType", customType,
                                "channelName", "Webhook告警",
                                "endpointConfig", "{\"url\":\"https://hook.local\"}",
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/admin/system/notify-channels/test")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "channelType", customType,
                                "target", "ops-room",
                                "content", "测试告警成功"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.sendStatus").value("MOCK_SUCCESS"))
                .andExpect(jsonPath("$.data.channelType").value(customType));

        // 分页查询发送日志（带 target 模糊搜索）
        MvcResult logsRes = mockMvc.perform(get("/api/v1/admin/system/notify-logs")
                        .param("page", "1")
                        .param("size", "15")
                        .param("target", "ops-room")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode logsData = readData(logsRes);
        Assertions.assertTrue(logsData.get("total").asLong() >= 1);
        Assertions.assertEquals(customType, logsData.get("records").get(0).get("channelType").asText());

        // 3. R3 细粒度运营报表
        jdbcTemplate.update(
                "INSERT INTO finance_safe_record (biz_no, user_id, record_type, amount, balance_after, remark, create_time) VALUES (?, ?, 'TRANSFER_IN', ?, ?, '转入', ?)",
                "P2_SAFE_IN_" + suffix, userId, new BigDecimal("300.0000"), new BigDecimal("300.0000"), now
        );
        jdbcTemplate.update(
                "INSERT INTO finance_safe_record (biz_no, user_id, record_type, amount, balance_after, remark, create_time) VALUES (?, ?, 'TRANSFER_OUT', ?, ?, '转出', ?)",
                "P2_SAFE_OUT_" + suffix, userId, new BigDecimal("100.0000"), new BigDecimal("200.0000"), now
        );
        jdbcTemplate.update(
                "INSERT INTO finance_safe_record (biz_no, user_id, record_type, amount, balance_after, remark, create_time) VALUES (?, ?, 'INTEREST', ?, ?, '结息', ?)",
                "P2_SAFE_INT_" + suffix, userId, new BigDecimal("1.5000"), new BigDecimal("201.5000"), now
        );

        MvcResult advRes = mockMvc.perform(get("/api/v1/admin/reports/advanced")
                        .param("days", "7")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode advData = readData(advRes);

        JsonNode tiers = advData.get("depositTiers");
        Assertions.assertTrue(tiers.get("firstDepositUsers").asLong() >= 1);
        Assertions.assertTrue(tiers.get("firstDepositAmount").decimalValue().compareTo(new BigDecimal("1000")) >= 0);
        Assertions.assertTrue(tiers.get("secondDepositUsers").asLong() >= 1);
        Assertions.assertTrue(tiers.get("secondDepositAmount").decimalValue().compareTo(new BigDecimal("500")) >= 0);
        Assertions.assertTrue(tiers.get("thirdPlusDepositUsers").asLong() >= 1);
        Assertions.assertTrue(tiers.get("thirdPlusDepositAmount").decimalValue().compareTo(new BigDecimal("200")) >= 0);

        JsonNode safeDaily = advData.get("safeDaily");
        Assertions.assertEquals(7, safeDaily.size());
        String todayStr = LocalDate.now(ZoneOffset.UTC).toString();
        JsonNode todaySafe = safeDaily.get(safeDaily.size() - 1);
        Assertions.assertEquals(todayStr, todaySafe.get("statDate").asText());
        Assertions.assertTrue(todaySafe.get("depositAmount").decimalValue().compareTo(new BigDecimal("300")) >= 0);
        Assertions.assertTrue(todaySafe.get("withdrawAmount").decimalValue().compareTo(new BigDecimal("100")) >= 0);
        Assertions.assertTrue(todaySafe.get("interestPaid").decimalValue().compareTo(new BigDecimal("1.5")) >= 0);

        JsonNode retention = advData.get("retentionSummary");
        Assertions.assertTrue(retention.get("totalMembers").asLong() >= 1);
        Assertions.assertTrue(retention.get("activeToday").asLong() >= 1);
        Assertions.assertTrue(retention.get("active7d").asLong() >= 1);
        Assertions.assertTrue(retention.get("rechargedMembers").asLong() >= 1);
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

    private JsonNode registerWithChannel(String account, String password, String nickname, String channelCode) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "password", password,
                                "nickname", nickname,
                                "channelCode", channelCode
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res);
    }

    private void loginH5(String account, String password) throws Exception {
        mockMvc.perform(post("/api/v1/h5/auth/login")
                        .header("X-Forwarded-For", "198.51.100.10")
                        .header("User-Agent", "P2Test/1.0")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    private JsonNode readData(MvcResult res) throws Exception {
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
    }
}
