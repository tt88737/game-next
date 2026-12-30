package com.gamenext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.activity.service.ChampionshipSyncScheduler;
import com.gamenext.finance.service.SafeInterestScheduler;
import com.gamenext.system.service.SiteMessageCleanupScheduler;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec30Batch1IntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SafeInterestScheduler safeInterestScheduler;

    @Autowired
    private ChampionshipSyncScheduler championshipSyncScheduler;

    @Autowired
    private SiteMessageCleanupScheduler siteMessageCleanupScheduler;

    @Test
    void shouldVerifyV27MenusAndSchedulersAndOpsAndUploadAndH5BetHistory() throws Exception {
        // 1. 校验 V27 新增菜单与角色授权
        Integer menuCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_menu WHERE id IN (70, 145, 146)", Integer.class);
        Assertions.assertEquals(3, menuCount);

        Integer roleMenuCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_role_menu WHERE role_id = 1 AND menu_id IN (70, 145, 146)", Integer.class);
        Assertions.assertEquals(3, roleMenuCount);

        String adminToken = loginAdmin("admin", "Admin@123");
        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);
        String h5Account = "spec30u" + suffix;
        JsonNode h5Login = registerH5(h5Account, "Pass@123456");
        Long userId = h5Login.get("userId").asLong();
        String h5Token = h5Login.get("token").asText();

        // 2. 校验定时任务
        // 2.1 SafeInterestScheduler
        Assertions.assertNotNull(safeInterestScheduler.settleDailyInterest());

        // 2.2 SiteMessageCleanupScheduler
        LocalDateTime oldTime = LocalDateTime.now(ZoneOffset.UTC).minusDays(95);
        jdbcTemplate.update(
                "INSERT INTO sys_site_message (user_id, title, content, is_read, create_time) VALUES (?, 'old-read', 'c1', 1, ?)",
                userId, Timestamp.valueOf(oldTime));
        jdbcTemplate.update(
                "INSERT INTO sys_site_message (user_id, title, content, is_read, create_time) VALUES (?, 'old-unread', 'c2', 0, ?)",
                userId, Timestamp.valueOf(oldTime));
        int cleaned = siteMessageCleanupScheduler.cleanupExpiredMessages();
        Assertions.assertTrue(cleaned >= 1);
        Integer remainingRead = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_site_message WHERE user_id = ? AND title = 'old-read'", Integer.class, userId);
        Integer remainingUnread = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_site_message WHERE user_id = ? AND title = 'old-unread'", Integer.class, userId);
        Assertions.assertEquals(0, remainingRead);
        Assertions.assertEquals(1, remainingUnread);

        // 2.3 ChampionshipSyncScheduler
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        jdbcTemplate.update(
                "INSERT INTO act_championship (title, start_time, end_time, prize_pool, status, create_time) VALUES (?, ?, ?, ?, 1, ?)",
                "Spec30锦标赛_" + suffix, Timestamp.valueOf(now.minusDays(2)), Timestamp.valueOf(now.minusMinutes(5)),
                new BigDecimal("100.0000"), Timestamp.valueOf(now.minusDays(2)));
        Long champId = jdbcTemplate.queryForObject(
                "SELECT id FROM act_championship WHERE title = ?", Long.class, "Spec30锦标赛_" + suffix);
        jdbcTemplate.update(
                "INSERT INTO act_championship_entry (championship_id, user_id, bet_amount, create_time, update_time) VALUES (?, ?, 500.0000, ?, ?)",
                champId, userId, Timestamp.valueOf(now.minusDays(1)), Timestamp.valueOf(now.minusDays(1)));
        int settledChamps = championshipSyncScheduler.settleExpiredChampionships();
        Assertions.assertTrue(settledChamps >= 1);
        Integer champStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM act_championship WHERE id = ?", Integer.class, champId);
        Assertions.assertEquals(0, champStatus);

        // 3. 校验运营接口：会员状态、重置密码、VIP配置编辑
        mockMvc.perform(put("/api/v1/admin/member/users/" + userId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(put("/api/v1/admin/member/users/" + userId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/admin/member/users/" + userId + "/reset-password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("newPassword", "NewPass@789"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        h5Token = loginH5(h5Account, "NewPass@789");

        mockMvc.perform(put("/api/v1/admin/growth/vip/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "levelName", "VIP1-调优",
                                "requiredExp", 1000,
                                "upgradeBonus", 18.00,
                                "weeklyBonus", 5.00,
                                "monthlyBonus", 20.00,
                                "washRate", 0.0050
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 4. 校验报表默认口径与游戏盈亏报表 / CSV 导出
        mockMvc.perform(get("/api/v1/admin/report/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(get("/api/v1/admin/report/daily")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(get("/api/v1/admin/report/agent")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(get("/api/v1/admin/reports/advanced")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/admin/reports/game")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(get("/api/v1/admin/reports/game/export")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, org.hamcrest.Matchers.containsString("text/csv")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("游戏类型,游戏编码,游戏名称")));

        // 5. 校验通用上传与静态映射（使用真实 PNG / JPEG 文件头魔数）
        byte[] realPngHeader = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D};
        MockMultipartFile validPng = new MockMultipartFile(
                "file", "avatar.png", "image/png", realPngHeader);
        MvcResult adminUploadRes = mockMvc.perform(multipart("/api/v1/admin/common/upload")
                        .file(validPng)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String uploadedUrl = readData(adminUploadRes).get("url").asText();
        Assertions.assertTrue(uploadedUrl.startsWith("/uploads/"));

        mockMvc.perform(get(uploadedUrl))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        byte[] realJpgHeader = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 'J', 'F', 'I', 'F'};
        MockMultipartFile h5Png = new MockMultipartFile(
                "file", "h5.jpg", "image/jpeg", realJpgHeader);
        mockMvc.perform(multipart("/api/v1/h5/common/upload")
                        .file(h5Png)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MockMultipartFile invalidTxt = new MockMultipartFile(
                "file", "bad.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/h5/common/upload")
                        .file(invalidTxt)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40001));

        // 6. 校验 H5 收藏、最近游玩与全局投注历史
        String gameCode = jdbcTemplate.queryForObject(
                "SELECT game_code FROM game_third_catalog WHERE status = 1 ORDER BY id ASC LIMIT 1", String.class);
        Assertions.assertNotNull(gameCode);

        mockMvc.perform(post("/api/v1/h5/game/third/favorite")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("gameCode", gameCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.favorited").value(true));

        mockMvc.perform(post("/api/v1/h5/game/third/launch")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("gameCode", gameCode, "mode", "REAL"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult favRecentRes = mockMvc.perform(get("/api/v1/h5/game/third/favorites-recent")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode favRecent = readData(favRecentRes);
        Assertions.assertTrue(favRecent.get("favoriteCodes").toString().contains(gameCode));
        Assertions.assertTrue(favRecent.get("recentCodes").toString().contains(gameCode));

        mockMvc.perform(get("/api/v1/h5/game/bet-history")
                        .param("type", "ALL")
                        .param("page", "1")
                        .param("size", "15")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records").isArray());
    }

    private String loginAdmin(String username, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res).get("token").asText();
    }

    private JsonNode registerH5(String account, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("account", account, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res);
    }

    private String loginH5(String account, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/h5/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("account", account, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res).get("token").asText();
    }

    private JsonNode readData(MvcResult res) throws Exception {
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
    }
}
