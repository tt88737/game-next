package com.gamenext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.game.dto.LotteryCurrentVO;
import com.gamenext.game.service.LotteryEngineService;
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
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ConfigWiringIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SysConfigQueryApi sysConfigQueryApi;

    @Autowired
    private LotteryEngineService lotteryEngineService;

    @Test
    void shouldExposePublicConfigAndWireSysConfigsInRealTime() throws Exception {
        // 1. 免登录访问公开配置接口，验证 V7 对齐后 lotteryFeeRate = 0.02
        MvcResult pubRes = mockMvc.perform(get("/api/v1/h5/public/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.siteName").value("Game Next"))
                .andExpect(jsonPath("$.data.minWithdrawAmount").value(100))
                .andExpect(jsonPath("$.data.safeDailyRate").value(0.001))
                .andExpect(jsonPath("$.data.checkinMinRecharge").value(100))
                .andExpect(jsonPath("$.data.lotteryFeeRate").value(0.02))
                .andReturn();
        Assertions.assertNotNull(readData(pubRes));

        String adminToken = loginAdmin("admin", "Admin@123");
        Long minWithdrawConfigId = findConfigIdByKey(adminToken, "min_withdraw_amount");
        Long lotteryFeeConfigId = findConfigIdByKey(adminToken, "lottery_fee_rate");

        try {
            // 2. 注册 H5 玩家 -> 充值 500 -> 绑卡 -> 测试 min_withdraw_amount 动态拦截
        MvcResult regRes = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", "cfguser01",
                                "password", "Player@123",
                                "nickname", "配置联动测试员"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode regData = readData(regRes);
        String h5Token = regData.get("token").asText();
        Long memberId = regData.get("userId").asLong();

        // 已登录态同样可访问公开配置
        mockMvc.perform(get("/api/v1/h5/public/config")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 人工加款 500（不产生 RCG 流水，避免干扰 Phase1IntegrationTest 的 RCG 计数断言）
        mockMvc.perform(post("/api/v1/admin/finance/manual-adjust")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", memberId,
                                "adjustType", "ADD",
                                "amount", "500.00",
                                "remark", "配置测试加款"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 绑卡
        MvcResult cardRes = mockMvc.perform(post("/api/v1/h5/finance/bank-cards")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bankName", "SBI",
                                "accountName", "Config User",
                                "cardNo", "6222029999888877",
                                "ifscCode", "SBIN0001234",
                                "isDefault", 1
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        Long cardId = readData(cardRes).asLong();

        // 后台修改 min_withdraw_amount 为 150
        updateConfig(adminToken, minWithdrawConfigId, "最低提现金额", "150", "finance");
        mockMvc.perform(get("/api/v1/h5/public/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.minWithdrawAmount").value(150));

        // 提现 120 应被拦截
        mockMvc.perform(post("/api/v1/h5/finance/withdraw")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bankCardId", cardId,
                                "amount", "120.00"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40001));

        // 后台改回 min_withdraw_amount 为 100 后，提现 120 成功
        updateConfig(adminToken, minWithdrawConfigId, "最低提现金额", "100", "finance");
        mockMvc.perform(post("/api/v1/h5/finance/withdraw")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bankCardId", cardId,
                                "amount", "120.00"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 3. 验证 lottery_fee_rate 动态读取与非法值/越界值兜底
        updateConfig(adminToken, lotteryFeeConfigId, "彩票抽水比例", "0.05", "game");
        Assertions.assertEquals(0, new BigDecimal("0.05").compareTo(
                sysConfigQueryApi.getDecimal("lottery_fee_rate", new BigDecimal("0.02"))));

        // 验证 LotteryEngineService 下单按 0.05 抽水（100 * 0.05 = 5）
        // 开盘窗口守卫：若距封盘 <= 8 秒（或非开放下注态），轮询等待新期开启后再取 current，避免跨封盘窗口抖动
        LotteryCurrentVO current = awaitBettableIssue("101");
        mockMvc.perform(post("/api/v1/h5/game/lottery/bet")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roomCode", "101",
                                "issueNo", current.getIssueNo(),
                                "playCode", "BIG_SMALL",
                                "betContent", "BIG",
                                "betAmount", "100.00"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.feeAmount").value(5.0));

        // 非法字符串 "not-a-number" -> SysConfigQueryApi 兜底 0.02
        updateConfig(adminToken, lotteryFeeConfigId, "彩票抽水比例", "not-a-number", "game");
        Assertions.assertEquals(0, new BigDecimal("0.02").compareTo(
                sysConfigQueryApi.getDecimal("lottery_fee_rate", new BigDecimal("0.02"))));
        mockMvc.perform(get("/api/v1/h5/public/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lotteryFeeRate").value(0.02));

        // 越界值 "0.6" (>= 0.5) -> 公开接口与 LotteryEngineService 兜底 0.02
        updateConfig(adminToken, lotteryFeeConfigId, "彩票抽水比例", "0.6", "game");
        mockMvc.perform(get("/api/v1/h5/public/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lotteryFeeRate").value(0.02));
        } finally {
            updateConfig(adminToken, minWithdrawConfigId, "最低提现金额", "100", "finance");
            updateConfig(adminToken, lotteryFeeConfigId, "彩票抽水比例", "0.02", "game");
        }
    }

    private LotteryCurrentVO awaitBettableIssue(String roomCode) throws InterruptedException {
        // 101 周期为 60s（默认封盘提前 5s），距封盘 <= 8s 时最多约 13s 切入新期，预留 16s 上限确保稳定
        long deadlineMs = System.currentTimeMillis() + 16_000L;
        LotteryCurrentVO current = lotteryEngineService.getCurrentInfo(roomCode);
        while ((current.isClosed() || current.getCloseCountdownSeconds() <= 8)
                && System.currentTimeMillis() < deadlineMs) {
            Thread.sleep(1000L);
            current = lotteryEngineService.getCurrentInfo(roomCode);
        }
        if (current.isClosed() || current.getCloseCountdownSeconds() <= 8) {
            Assertions.fail("等待房间 " + roomCode + " 开启可下注新期超时: issueNo=" + current.getIssueNo()
                    + ", closed=" + current.isClosed()
                    + ", closeCountdownSeconds=" + current.getCloseCountdownSeconds());
        }
        return current;
    }

    private Long findConfigIdByKey(String adminToken, String key) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/admin/system/configs")
                        .param("keyword", key)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode records = readData(res).get("records");
        for (JsonNode r : records) {
            if (key.equals(r.get("configKey").asText())) {
                return r.get("id").asLong();
            }
        }
        throw new IllegalStateException("未找到系统参数: " + key);
    }

    private void updateConfig(String adminToken, Long id, String name, String value, String group) throws Exception {
        mockMvc.perform(put("/api/v1/admin/system/configs/" + id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "configName", name,
                                "configValue", value,
                                "configGroup", group,
                                "remark", "集成测试修改"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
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

    private JsonNode readData(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("data");
    }
}
