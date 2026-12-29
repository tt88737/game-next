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

import java.sql.Timestamp;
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
class Spec36ThirdRiskAndBaselineIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldEnforceThirdBlacklistAndQueryHighWinAlerts() throws Exception {
        // 1. 校验 V33 迁移菜单与权限
        Integer menuCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_menu WHERE id IN (78, 161)",
                Integer.class);
        Assertions.assertEquals(2, menuCount);

        String adminToken = loginAdmin("admin", "Admin@123");
        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);
        String account = "spec36u" + suffix;
        JsonNode memberNode = registerH5(account, "Pass@123456");
        long userId = memberNode.get("userId").asLong();
        String memberToken = memberNode.get("token").asText();

        // 2. 正常状态下可启动 PG_SOFT 游戏 (FORTUNE_TIGER)
        mockMvc.perform(post("/api/v1/h5/game/third/launch")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "gameCode", "FORTUNE_TIGER",
                                "mode", "REAL",
                                "device", "H5"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 3. 按 account 将会员加入 PG_SOFT 黑名单
        MvcResult addResult = mockMvc.perform(post("/api/v1/admin/game/third/blacklist")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "providerCode", "PG_SOFT",
                                "reason", "测试厂商黑名单拦截"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long blacklistId = objectMapper.readTree(addResult.getResponse().getContentAsString()).get("data").asLong();

        // 4. 分页查询黑名单
        mockMvc.perform(get("/api/v1/admin/game/third/blacklist")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("userId", String.valueOf(userId))
                        .param("providerCode", "PG_SOFT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].account").value(account));

        // 5. 黑名单拦截 launchThirdGame 与 playSimRound
        mockMvc.perform(post("/api/v1/h5/game/third/launch")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "gameCode", "FORTUNE_TIGER",
                                "mode", "REAL",
                                "device", "H5"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40300))
                .andExpect(jsonPath("$.message").value("您已被限制进入该游戏场馆"));

        mockMvc.perform(post("/api/v1/h5/game/third/sim-round")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roundOrderNo", "SIM36_" + suffix,
                                "gameCode", "FORTUNE_TIGER",
                                "betAmount", 10,
                                "outcome", "WIN"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40300))
                .andExpect(jsonPath("$.message").value("您已被限制进入该游戏场馆"));

        // 6. 移除 PG_SOFT 黑名单后恢复正常
        mockMvc.perform(delete("/api/v1/admin/game/third/blacklist/{id}", blacklistId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/h5/game/third/launch")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "gameCode", "FORTUNE_TIGER",
                                "mode", "REAL",
                                "device", "H5"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 7. 加入 ALL 通配黑名单，同样拦截 PG_SOFT
        MvcResult addAllResult = mockMvc.perform(post("/api/v1/admin/game/third/blacklist")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", userId,
                                "providerCode", "ALL",
                                "reason", "全厂商风控"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long allBlacklistId = objectMapper.readTree(addAllResult.getResponse().getContentAsString()).get("data").asLong();

        mockMvc.perform(post("/api/v1/h5/game/third/launch")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "gameCode", "FORTUNE_TIGER",
                                "mode", "REAL",
                                "device", "H5"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40300))
                .andExpect(jsonPath("$.message").value("您已被限制进入该游戏场馆"));

        mockMvc.perform(delete("/api/v1/admin/game/third/blacklist/{id}", allBlacklistId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());

        // 8. 插入一条大额盈利注单与一条高倍异常注单，验证 high-win-alerts 查询
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        jdbcTemplate.update(
                "INSERT INTO game_third_round (round_order_no, user_id, game_code, provider_code, bet_amount, win_amount, outcome, status, external_round_id, valid_bet_amount, currency, create_time, settle_time) " +
                        "VALUES (?, ?, 'FORTUNE_TIGER', 'PG_SOFT', 100.0000, 880.0000, 'WIN', 1, ?, 100.0000, 'BRL', ?, ?)",
                "HIGH36_" + suffix, userId, "EXT_HIGH_" + suffix, Timestamp.valueOf(now), Timestamp.valueOf(now));

        mockMvc.perform(get("/api/v1/admin/game/third/high-win-alerts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("minWinAmount", "500")
                        .param("providerCode", "PG_SOFT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records[0].roundOrderNo").value("HIGH36_" + suffix))
                .andExpect(jsonPath("$.data.records[0].account").value(account));
    }

    private String loginAdmin(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("data").get("token").asText();
    }

    private JsonNode registerH5(String account, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("data");
    }
}
