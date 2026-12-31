package com.gamenext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.event.BetSettledEvent;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec39WaveCBackendIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MemberGrowthService memberGrowthService;

    @Test
    void shouldSupportWaveCCohortFingerprintAntiSelfBrushAndActivities() throws Exception {
        String adminToken = loginAdmin();
        String suffix = String.valueOf(System.currentTimeMillis() % 100000);
        String sharedFp = "fp_wavec_" + suffix;
        String channelCode = "CH_WC_" + suffix;

        // 1. 注册上级与下级，分别通过 body.deviceFp 与 header X-Device-Fp 采集设备指纹
        String parentAccount = "wc_p_" + suffix;
        MvcResult parentRegRes = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", parentAccount,
                                "password", "Pass@1234",
                                "nickname", parentAccount,
                                "channelCode", channelCode,
                                "deviceFp", sharedFp
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String parentInviteCode = readData(parentRegRes).get("inviteCode").asText();
        String parentToken = readData(parentRegRes).get("token").asText();
        Long parentId = jdbcTemplate.queryForObject(
                "SELECT id FROM member_user WHERE account = ?", Long.class, parentAccount);

        String childAccount = "wc_c_" + suffix;
        mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", childAccount,
                                "password", "Pass@1234",
                                "nickname", childAccount,
                                "inviteCode", parentInviteCode,
                                "channelCode", channelCode
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 下级通过 X-Device-Fp 请求头登录
        mockMvc.perform(post("/api/v1/h5/auth/login")
                        .header("X-Device-Fp", sharedFp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", childAccount,
                                "password", "Pass@1234"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        Long childId = jdbcTemplate.queryForObject(
                "SELECT id FROM member_user WHERE account = ?", Long.class, childAccount);

        // 2. 同设备指纹排查接口
        MvcResult sameDevRes = mockMvc.perform(get("/api/v1/admin/member/risk/same-device")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode sameDevList = readData(sameDevRes);
        boolean foundSharedFp = false;
        for (JsonNode item : sameDevList) {
            if (sharedFp.equals(item.get("deviceFp").asText())) {
                foundSharedFp = true;
                Assertions.assertTrue(item.get("accountCount").asInt() >= 2);
                break;
            }
        }
        Assertions.assertTrue(foundSharedFp, "应能查出同设备指纹关联的 2 个账号");

        // 3. Cohort 留存队列接口（按渠道过滤）
        MvcResult cohortRes = mockMvc.perform(get("/api/v1/admin/report/cohort")
                        .param("days", "14")
                        .param("channelCode", channelCode)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode cohortList = readData(cohortRes);
        Assertions.assertEquals(14, cohortList.size());
        Assertions.assertEquals(2L, cohortList.get(0).get("regCount").asLong());

        // 4. 代理反自刷门禁：开启时同设备/同IP跳过返佣，关闭时正常计佣
        jdbcTemplate.update("UPDATE sys_config SET config_value = '1' WHERE config_key = 'rebate_anti_self_brush'");
        memberGrowthService.handleBetSettled(new BetSettledEvent(
                "WC_BET_SKIP_" + suffix, childId, "PK10", new BigDecimal("1000.00")));
        Integer skipCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM member_rebate_record WHERE order_no = ?",
                Integer.class, "WC_BET_SKIP_" + suffix);
        Assertions.assertEquals(0, skipCount);

        jdbcTemplate.update("UPDATE sys_config SET config_value = '0' WHERE config_key = 'rebate_anti_self_brush'");
        memberGrowthService.handleBetSettled(new BetSettledEvent(
                "WC_BET_PASS_" + suffix, childId, "PK10", new BigDecimal("1000.00")));
        Integer passCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM member_rebate_record WHERE order_no = ? AND beneficiary_id = ?",
                Integer.class, "WC_BET_PASS_" + suffix, parentId);
        Assertions.assertEquals(1, passCount);
        jdbcTemplate.update("UPDATE sys_config SET config_value = '1' WHERE config_key = 'rebate_anti_self_brush'");

        // 5. 连续签到积分补签卡（扣积分 + 记流水 + 补发奖励 + 每天最多 1 次）
        jdbcTemplate.update(
                "INSERT INTO mall_score_account (user_id, score, total_earned, update_time) VALUES (?, 200, 200, CURRENT_TIMESTAMP) " +
                        "ON DUPLICATE KEY UPDATE score = 200",
                parentId);

        mockMvc.perform(post("/api/v1/h5/activity/check-in/makeup")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.scoreCost").value(50));

        Long remainingScore = jdbcTemplate.queryForObject(
                "SELECT score FROM mall_score_account WHERE user_id = ?", Long.class, parentId);
        Assertions.assertEquals(150L, remainingScore);

        Integer ledgerCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_score_ledger WHERE user_id = ? AND biz_type = 'CHECK_IN_MAKEUP' AND delta = -50",
                Integer.class, parentId);
        Assertions.assertEquals(1, ledgerCount);

        // 重复补签应被拦截
        mockMvc.perform(post("/api/v1/h5/activity/check-in/makeup")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.not(0)));

        // 6. 客户端安装见面礼（幂等领取一次）
        String installDeviceFp = "spec39-fp-" + suffix;
        mockMvc.perform(post("/api/v1/h5/activity/app-install-bonus/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken)
                        .header("X-Client-Mode", "pwa-standalone")
                        .header("X-Device-Fp", installDeviceFp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.amount").value(8.0));

        mockMvc.perform(post("/api/v1/h5/activity/app-install-bonus/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken)
                        .header("X-Client-Mode", "pwa-standalone")
                        .header("X-Device-Fp", installDeviceFp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.not(0)));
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
        JsonNode root = objectMapper.readTree(res.getResponse().getContentAsString());
        return root.get("data");
    }
}
