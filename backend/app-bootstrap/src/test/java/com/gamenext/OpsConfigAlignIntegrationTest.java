package com.gamenext;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.event.BetSettledEvent;
import com.gamenext.member.entity.MemberRebateRecord;
import com.gamenext.member.mapper.MemberRebateRecordMapper;
import com.gamenext.member.service.MemberGrowthService;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpsConfigAlignIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MemberGrowthService memberGrowthService;

    @Autowired
    private MemberRebateRecordMapper rebateRecordMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldAlignPayChannelsActivityRulesAndRebateConfigs() throws Exception {
        String adminToken = loginAdmin();

        // 1. 验证 V11 菜单与预置种子
        MvcResult menusRes = mockMvc.perform(get("/api/v1/admin/auth/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String menusJson = readData(menusRes).toString();
        Assertions.assertTrue(menusJson.contains("/finance/channels"));
        Assertions.assertTrue(menusJson.contains("/activity/rules"));
        Assertions.assertTrue(menusJson.contains("/growth/rebate-config"));

        mockMvc.perform(get("/api/v1/admin/finance/channels")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));

        mockMvc.perform(get("/api/v1/admin/activity/tiers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(14));

        MvcResult slotsInitRes = mockMvc.perform(get("/api/v1/admin/activity/turntable-slots")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(8))
                .andReturn();
        JsonNode initSlots = readData(slotsInitRes);

        MvcResult rebateInitRes = mockMvc.perform(get("/api/v1/admin/growth/rebate-configs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(6))
                .andReturn();
        JsonNode initRebates = readData(rebateInitRes);

        // 2. 支付通道 CRUD 及超限额 / 停用拦截
        JsonNode regUser = register("opsuser01", "Pass@1234", "运营测试员", null);
        String h5Token = regUser.get("token").asText();

        mockMvc.perform(get("/api/v1/h5/finance/channels")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));

        MvcResult createChannelRes = mockMvc.perform(post("/api/v1/admin/finance/channels")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("channelCode", "ALIPAY_H5"),
                                Map.entry("channelName", "支付宝H5"),
                                Map.entry("channelType", "FAST"),
                                Map.entry("accountName", "支付宝专户"),
                                Map.entry("accountNo", "ALI-MCH-001"),
                                Map.entry("minAmount", "50.00"),
                                Map.entry("maxAmount", "1000.00"),
                                Map.entry("bonusRate", "0.0200"),
                                Map.entry("sortOrder", 4),
                                Map.entry("status", 1),
                                Map.entry("remark", "测试通道")
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long alipayChannelId = readData(createChannelRes).asLong();

        // 低于最低限额 50.00 应拦截
        mockMvc.perform(post("/api/v1/h5/finance/recharge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", "20.00",
                                "channelName", "支付宝H5"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40001));

        // 合法金额 200.00 应放行
        mockMvc.perform(post("/api/v1/h5/finance/recharge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", "200.00",
                                "channelName", "支付宝H5"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 停用该通道后，H5 列表不再返回且充值被拦截
        mockMvc.perform(put("/api/v1/admin/finance/channels/" + alipayChannelId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("channelCode", "ALIPAY_H5"),
                                Map.entry("channelName", "支付宝H5"),
                                Map.entry("channelType", "FAST"),
                                Map.entry("accountName", "支付宝专户"),
                                Map.entry("accountNo", "ALI-MCH-001"),
                                Map.entry("minAmount", "50.00"),
                                Map.entry("maxAmount", "1000.00"),
                                Map.entry("bonusRate", "0.0200"),
                                Map.entry("sortOrder", 4),
                                Map.entry("status", 0),
                                Map.entry("remark", "已停用")
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/h5/finance/channels")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));

        mockMvc.perform(post("/api/v1/h5/finance/recharge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", "200.00",
                                "channelName", "支付宝H5"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        // 3. 活动档位与大转盘修改生效
        MvcResult checkInTiersRes = mockMvc.perform(get("/api/v1/admin/activity/tiers")
                        .param("actCode", "CHECK_IN")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        Long day1TierId = readData(checkInTiersRes).get(0).get("id").asLong();

        mockMvc.perform(put("/api/v1/admin/activity/tiers/" + day1TierId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "tierName", "第1天",
                                "thresholdAmount", "0.00",
                                "rewardAmount", "15.00",
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult checkInInfoRes = mockMvc.perform(get("/api/v1/h5/activity/check-in/info")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode checkInData = readData(checkInInfoRes);
        Assertions.assertEquals(0, new BigDecimal("15.00").compareTo(checkInData.get("nextReward").decimalValue()));
        Assertions.assertEquals(0, new BigDecimal("15.00").compareTo(checkInData.get("tiers").get(0).get("rewardAmount").decimalValue()));

        // 恢复签到第1天默认配置
        mockMvc.perform(put("/api/v1/admin/activity/tiers/" + day1TierId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "tierName", "第1天",
                                "thresholdAmount", "0.00",
                                "rewardAmount", "10.00",
                                "status", 1
                        ))))
                .andExpect(status().isOk());

        // 大转盘：将第2格权重设为 100，其余格设为 0，抽奖必中第2格
        for (int i = 0; i < initSlots.size(); i++) {
            JsonNode slot = initSlots.get(i);
            int slotNo = slot.get("slotNo").asInt();
            mockMvc.perform(put("/api/v1/admin/activity/turntable-slots/" + slot.get("id").asLong())
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "label", slotNo == 2 ? "1元幸运红包" : slot.get("label").asText(),
                                    "rewardAmount", slot.get("rewardAmount").decimalValue(),
                                    "weight", slotNo == 2 ? 100 : 0,
                                    "status", 1
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));
        }

        MvcResult spinRes = mockMvc.perform(post("/api/v1/h5/activity/turntable/spin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode spinData = readData(spinRes);
        Assertions.assertEquals(2, spinData.get("slotNo").asInt());
        Assertions.assertEquals("1元幸运红包", spinData.get("label").asText());

        // 恢复大转盘默认配置
        for (int i = 0; i < initSlots.size(); i++) {
            JsonNode slot = initSlots.get(i);
            mockMvc.perform(put("/api/v1/admin/activity/turntable-slots/" + slot.get("id").asLong())
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "label", slot.get("label").asText(),
                                    "rewardAmount", slot.get("rewardAmount").decimalValue(),
                                    "weight", slot.get("weight").asInt(),
                                    "status", slot.get("status").asInt()
                            ))))
                    .andExpect(status().isOk());
        }

        // 4. 返佣比例修改生效
        JsonNode agent = register("opsAg01", "Pass@1234", "运营代理", null);
        String agentToken = agent.get("token").asText();
        String inviteCode = agent.get("inviteCode").asText();
        JsonNode player = register("opsPl01", "Pass@1234", "运营玩家", inviteCode);
        Long playerId = player.get("userId").asLong();

        Long level1Id = initRebates.get(0).get("id").asLong();
        mockMvc.perform(put("/api/v1/admin/growth/rebate-configs/" + level1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "levelName", "一级代理",
                                "rebateRate", "0.0200",
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        jdbcTemplate.update("UPDATE sys_config SET config_value = '0' WHERE config_key = 'rebate_anti_self_brush'");
        try {
            memberGrowthService.handleBetSettled(new BetSettledEvent(
                    "OPS-BET-001", playerId, "WINGO", new BigDecimal("100.0000")
            ));
        } finally {
            jdbcTemplate.update("UPDATE sys_config SET config_value = '1' WHERE config_key = 'rebate_anti_self_brush'");
        }

        MvcResult promoRes1 = mockMvc.perform(get("/api/v1/h5/growth/promotion/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + agentToken))
                .andExpect(status().isOk())
                .andReturn();
        Assertions.assertEquals(0, new BigDecimal("2.0000")
                .compareTo(readData(promoRes1).get("pendingRebate").decimalValue()));

        // 停用 1 级返佣后，再下注不应累加返佣
        mockMvc.perform(put("/api/v1/admin/growth/rebate-configs/" + level1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "levelName", "一级代理",
                                "rebateRate", "0.0200",
                                "status", 0
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        memberGrowthService.handleBetSettled(new BetSettledEvent(
                "OPS-BET-002", playerId, "WINGO", new BigDecimal("100.0000")
        ));

        MvcResult promoRes2 = mockMvc.perform(get("/api/v1/h5/growth/promotion/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + agentToken))
                .andExpect(status().isOk())
                .andReturn();
        Assertions.assertEquals(0, new BigDecimal("2.0000")
                .compareTo(readData(promoRes2).get("pendingRebate").decimalValue()));

        // 恢复 1 级返佣默认配置并清理测试产生的返佣记录，避免污染其他集成测试
        mockMvc.perform(put("/api/v1/admin/growth/rebate-configs/" + level1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "levelName", "一级代理",
                                "rebateRate", "0.0060",
                                "status", 1
                        ))))
                .andExpect(status().isOk());
        rebateRecordMapper.delete(
                new LambdaQueryWrapper<MemberRebateRecord>()
                        .in(MemberRebateRecord::getOrderNo, "OPS-BET-001", "OPS-BET-002")
        );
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

    private JsonNode register(String account, String password, String nickname, String inviteCode) throws Exception {
        Map<String, Object> body = inviteCode == null
                ? Map.of("account", account, "password", password, "nickname", nickname)
                : Map.of("account", account, "password", password, "nickname", nickname, "inviteCode", inviteCode);
        MvcResult res = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res);
    }

    private JsonNode readData(MvcResult res) throws Exception {
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
    }
}
