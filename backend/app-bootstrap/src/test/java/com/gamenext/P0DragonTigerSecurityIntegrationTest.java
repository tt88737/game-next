package com.gamenext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.member.service.TotpUtils;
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
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class P0DragonTigerSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldSupportDragonTigerLongDragonAndMemberSecurity2FA() throws Exception {
        String adminToken = loginAdmin();
        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);

        // 1. 验证 V16 按钮权限 member:user:reset-totp
        MvcResult treeRes = mockMvc.perform(get("/api/v1/admin/system/menus/tree")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Assertions.assertTrue(readData(treeRes).toString().contains("member:user:reset-totp"));

        // 2. 注册测试会员并充值 1000
        String account = "p0user" + suffix;
        JsonNode regData = register(account, "Pass@1234", "P0Tester");
        String h5Token = regData.get("token").asText();
        Long userId = regData.get("userId").asLong();

        jdbcTemplate.update(
                "UPDATE finance_wallet SET balance = balance + 1000.0000 WHERE user_id = ?",
                userId
        );

        // 3. R1 龙虎斗元数据、下注、预设开奖与结算
        MvcResult metaRes = mockMvc.perform(get("/api/v1/h5/game/lottery/meta")
                        .param("gameKind", "DRAGON_TIGER")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode metaData = readData(metaRes);
        Assertions.assertTrue(metaData.get("rooms").size() >= 1);
        Assertions.assertEquals(3, metaData.get("plays").size());

        MvcResult currentRes = mockMvc.perform(get("/api/v1/h5/game/lottery/current")
                        .param("roomCode", "501")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode currentData = readData(currentRes);
        Long issueId = currentData.get("issueId").asLong();
        String issueNo = currentData.get("issueNo").asText();
        // 避免测试运行在每分钟最后5秒封盘窗口时偶发失败
        jdbcTemplate.update(
                "UPDATE game_lottery_issue SET status = 0, close_time = ?, draw_time = ? WHERE id = ?",
                LocalDateTime.now(ZoneOffset.UTC).plusSeconds(30),
                LocalDateTime.now(ZoneOffset.UTC).plusSeconds(35),
                issueId
        );

        // 下注 DRAGON 100 元
        mockMvc.perform(post("/api/v1/h5/game/lottery/bet")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roomCode", "501",
                                "issueNo", issueNo,
                                "playCode", "SIDE",
                                "betContent", "DRAGON",
                                "betAmount", new BigDecimal("100.00")
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 后台预设开奖 龙10:虎3 并立即开奖
        mockMvc.perform(post("/api/v1/admin/game/lottery/issues/" + issueId + "/preset")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("presetResult", "龙10:虎3"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/admin/game/lottery/issues/" + issueId + "/draw-now")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 核验注单已中奖且赔率为 1.9500
        MvcResult myBetsRes = mockMvc.perform(get("/api/v1/h5/game/lottery/my-bets")
                        .param("gameKind", "DRAGON_TIGER")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode betRecord = readData(myBetsRes).get("records").get(0);
        Assertions.assertEquals(1, betRecord.get("status").asInt());
        Assertions.assertEquals(0, new BigDecimal("1.9500").compareTo(betRecord.get("odds").decimalValue()));
        Assertions.assertTrue(betRecord.get("winAmount").decimalValue().compareTo(BigDecimal.ZERO) > 0);

        // 4. R1 长龙助手：再插入 2 期已开奖的 501 龙赢记录，连出 >= 3
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        for (int i = 1; i <= 2; i++) {
            jdbcTemplate.update(
                    "INSERT INTO game_lottery_issue (game_kind, room_code, issue_no, status, draw_result, draw_detail_json, open_time, close_time, draw_time) "
                            + "VALUES ('DRAGON_TIGER', '501', ?, 2, '龙11:虎2', '{\"winner\":\"DRAGON\"}', ?, ?, ?)",
                    "LD501" + suffix + i,
                    now.minusMinutes(10 - i),
                    now.minusMinutes(10 - i),
                    now.minusMinutes(9 - i)
            );
        }

        MvcResult ldRes = mockMvc.perform(get("/api/v1/h5/game/lottery/long-dragon")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode ldList = readData(ldRes);
        boolean foundDtLongDragon = false;
        for (JsonNode item : ldList) {
            if ("DRAGON_TIGER".equals(item.get("gameCode").asText())
                    && "DRAGON".equals(item.get("betOption").asText())
                    && item.get("streakCount").asInt() >= 3) {
                foundDtLongDragon = true;
                Assertions.assertEquals(0, new BigDecimal("1.9500").compareTo(item.get("odds").decimalValue()));
                break;
            }
        }
        Assertions.assertTrue(foundDtLongDragon, "应命中龙虎斗长龙提醒");

        // 5. R2 C端账号安全：未绑定联系方式时忘记密码应返回业务错误
        mockMvc.perform(post("/api/v1/h5/auth/forget-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "contact", "13800138000",
                                "newPassword", "NewPass@123"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.not(0)));

        // 绑定手机与邮箱
        String phone = "138" + suffix + "00";
        String email = account + "@example.com";
        mockMvc.perform(post("/api/v1/h5/member/bind-contact")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "phone", phone,
                                "email", email
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 修改头像
        mockMvc.perform(post("/api/v1/h5/member/avatar")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("avatar", "avatar-5"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 修改密码并验证登录
        mockMvc.perform(post("/api/v1/h5/member/change-password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "oldPassword", "Pass@1234",
                                "newPassword", "Pass@5678"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        h5Token = loginH5(account, "Pass@5678");

        // 忘记密码通过绑定手机重置，并验证新密码登录
        mockMvc.perform(post("/api/v1/h5/auth/forget-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "contact", phone,
                                "newPassword", "Reset@9999"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        h5Token = loginH5(account, "Reset@9999");

        // 6. R2 Google 2FA (TOTP) 绑定、启用、关闭、再次启用、后台重置
        MvcResult setupRes = mockMvc.perform(post("/api/v1/h5/member/totp/setup")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String secret = readData(setupRes).get("secret").asText();
        String otpauthUrl = readData(setupRes).get("otpauthUrl").asText();
        Assertions.assertTrue(otpauthUrl.startsWith("otpauth://totp/"));

        String validCode = TotpUtils.generateCurrentCode(secret);
        mockMvc.perform(post("/api/v1/h5/member/totp/enable")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", validCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 核验 profile 返回新字段
        MvcResult profileRes1 = mockMvc.perform(get("/api/v1/h5/member/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode p1 = readData(profileRes1);
        Assertions.assertEquals("avatar-5", p1.get("avatar").asText());
        Assertions.assertEquals(phone, p1.get("phone").asText());
        Assertions.assertEquals(email, p1.get("email").asText());
        Assertions.assertTrue(p1.get("totpEnabled").asBoolean());

        // 关闭 2FA 后再重新绑定启用
        mockMvc.perform(post("/api/v1/h5/member/totp/disable")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", TotpUtils.generateCurrentCode(secret)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult setupRes2 = mockMvc.perform(post("/api/v1/h5/member/totp/setup")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String secret2 = readData(setupRes2).get("secret").asText();
        mockMvc.perform(post("/api/v1/h5/member/totp/enable")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", TotpUtils.generateCurrentCode(secret2)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 后台管理员重置会员 2FA
        mockMvc.perform(post("/api/v1/admin/members/" + userId + "/reset-totp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult profileRes2 = mockMvc.perform(get("/api/v1/h5/member/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Assertions.assertFalse(readData(profileRes2).get("totpEnabled").asBoolean());

        // 7. 验证 bind-contact 跨账号唯一性校验
        String secondToken = register("p0other" + suffix, "Pass@1234", "OtherUser").get("token").asText();
        mockMvc.perform(post("/api/v1/h5/member/bind-contact")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + secondToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("phone", phone))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40900));

        // 8. 验证 forget-password 防爆破频控（连续失败5次后第6次触发频控）
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/h5/auth/forget-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "account", account,
                                    "contact", "wrong-contact",
                                    "newPassword", "Try@1234"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(40001));
        }
        mockMvc.perform(post("/api/v1/h5/auth/forget-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "contact", phone,
                                "newPassword", "Try@1234"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));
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

    private String loginH5(String account, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/h5/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res).get("token").asText();
    }

    private JsonNode register(String account, String password, String nickname) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "password", password,
                                "nickname", nickname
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
