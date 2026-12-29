package com.gamenext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.util.TotpUtils;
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

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminGoogle2FAIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldEnforceAdminGoogle2FASwitchBindLoginAndReset() throws Exception {
        // 1. 全局开关默认关闭，超级管理员正常登录
        String superToken = loginAdmin("admin", "Admin@123", null)
                .get("token").asText();
        Assertions.assertFalse(superToken.isBlank());

        // 校验 V20 按钮权限 system:user:totp 已入库并授权给超级管理员
        MvcResult treeRes = mockMvc.perform(get("/api/v1/admin/system/menus/tree")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Assertions.assertTrue(readData(treeRes).toString().contains("system:user:totp"));

        // 校验默认开关状态为 false
        mockMvc.perform(get("/api/v1/admin/system/users/google-auth-switch")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.enabled").value(false));

        // 创建一个测试管理员用于 2FA 全流程验证
        String testUsername = "totp_op_" + (System.currentTimeMillis() % 1000000);
        MvcResult createUserRes = mockMvc.perform(post("/api/v1/admin/system/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", testUsername,
                                "password", "Admin@123",
                                "nickname", "2FA测试管理员",
                                "roleIds", List.of(1)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long testUserId = readData(createUserRes).asLong();

        // 关闭开关时，新管理员可直接登录
        JsonNode normalLogin = loginAdmin(testUsername, "Admin@123", null);
        Assertions.assertFalse(normalLogin.get("token").asText().isBlank());
        Assertions.assertFalse(normalLogin.get("needTotpBind").asBoolean());
        Assertions.assertFalse(normalLogin.get("needTotpCode").asBoolean());

        // 2. 开启全局谷歌二步登录开关
        mockMvc.perform(put("/api/v1/admin/system/users/google-auth-switch")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("enabled", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        try {
            mockMvc.perform(get("/api/v1/admin/system/users/google-auth-switch")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.enabled").value(true));

            // 3. 未绑定管理员登录：返回 needTotpBind=true + bindToken + totpSecret + otpauthUrl，无正式 token
            JsonNode bindPrompt = loginAdmin(testUsername, "Admin@123", null);
            Assertions.assertTrue(bindPrompt.get("token").isNull());
            Assertions.assertTrue(bindPrompt.get("needTotpBind").asBoolean());
            Assertions.assertFalse(bindPrompt.get("needTotpCode").asBoolean());
            String bindToken = bindPrompt.get("bindToken").asText();
            String totpSecret = bindPrompt.get("totpSecret").asText();
            String otpauthUrl = bindPrompt.get("otpauthUrl").asText();
            Assertions.assertFalse(bindToken.isBlank());
            Assertions.assertFalse(totpSecret.isBlank());
            Assertions.assertTrue(otpauthUrl.startsWith("otpauth://totp/"));

            // 4. bindToken 不可用于访问受保护的管理端接口
            mockMvc.perform(get("/api/v1/admin/system/users")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + bindToken))
                    .andExpect(status().isUnauthorized());

            // 5. 调用 /totp/bind-and-login：错误动态码被拒绝
            mockMvc.perform(post("/api/v1/admin/auth/totp/bind-and-login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "bindToken", bindToken,
                                    "totpCode", "000000"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(50000));

            // 正确动态码绑定成功并返回正式 token
            String validCode = TotpUtils.generateCurrentCode(totpSecret);
            MvcResult bindSuccessRes = mockMvc.perform(post("/api/v1/admin/auth/totp/bind-and-login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "bindToken", bindToken,
                                    "totpCode", validCode
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            JsonNode bindSuccessData = readData(bindSuccessRes);
            String formalToken = bindSuccessData.get("token").asText();
            Assertions.assertFalse(formalToken.isBlank());
            Assertions.assertFalse(bindSuccessData.get("needTotpBind").asBoolean());
            Assertions.assertFalse(bindSuccessData.get("needTotpCode").asBoolean());

            // bindToken 一次性有效，绑定后立即销毁
            mockMvc.perform(post("/api/v1/admin/auth/totp/bind-and-login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "bindToken", bindToken,
                                    "totpCode", validCode
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(40100));

            // 6. 后续登录未传 totpCode 返回 needTotpCode=true
            JsonNode codePrompt = loginAdmin(testUsername, "Admin@123", null);
            Assertions.assertTrue(codePrompt.get("token").isNull());
            Assertions.assertTrue(codePrompt.get("needTotpCode").asBoolean());
            Assertions.assertFalse(codePrompt.get("needTotpBind").asBoolean());

            // 传错误 totpCode 被拒绝
            mockMvc.perform(post("/api/v1/admin/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "username", testUsername,
                                    "password", "Admin@123",
                                    "totpCode", "000000"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(50000));

            // 传正确 totpCode 登录成功
            JsonNode codeLoginSuccess = loginAdmin(testUsername, "Admin@123", TotpUtils.generateCurrentCode(totpSecret));
            Assertions.assertFalse(codeLoginSuccess.get("token").asText().isBlank());

            // 7. 列表接口校验 totpEnabled=1, totpBound=true
            JsonNode userRow = findUserRow(superToken, testUsername);
            Assertions.assertEquals(1, userRow.get("totpEnabled").asInt());
            Assertions.assertTrue(userRow.get("totpBound").asBoolean());

            // 重置 2FA 后恢复未绑定状态
            mockMvc.perform(post("/api/v1/admin/system/users/" + testUserId + "/totp/reset")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            JsonNode resetRow = findUserRow(superToken, testUsername);
            Assertions.assertEquals(0, resetRow.get("totpEnabled").asInt());
            Assertions.assertFalse(resetRow.get("totpBound").asBoolean());

            // 后台手动 setup + enable + status 开关验证
            MvcResult setupRes = mockMvc.perform(post("/api/v1/admin/system/users/" + testUserId + "/totp/setup")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            String setupSecret = readData(setupRes).get("secret").asText();
            Assertions.assertFalse(setupSecret.isBlank());

            mockMvc.perform(post("/api/v1/admin/system/users/" + testUserId + "/totp/enable")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "code", TotpUtils.generateCurrentCode(setupSecret)
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            mockMvc.perform(put("/api/v1/admin/system/users/" + testUserId + "/totp/status")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("enabled", false))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            JsonNode disabledRow = findUserRow(superToken, testUsername);
            Assertions.assertEquals(0, disabledRow.get("totpEnabled").asInt());
            Assertions.assertTrue(disabledRow.get("totpBound").asBoolean());
        } finally {
            // 恢复全局开关为 false 并清理测试管理员，避免影响同测试库中其他集成测试
            mockMvc.perform(put("/api/v1/admin/system/users/google-auth-switch")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("enabled", false))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));
            jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", testUserId);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", testUserId);
        }
    }

    private JsonNode loginAdmin(String username, String password, String totpCode) throws Exception {
        Map<String, Object> body = totpCode == null
                ? Map.of("username", username, "password", password)
                : Map.of("username", username, "password", password, "totpCode", totpCode);
        MvcResult res = mockMvc.perform(post("/api/v1/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res);
    }

    private JsonNode findUserRow(String superToken, String username) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/admin/system/users")
                        .param("username", username)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode records = readData(res).get("records");
        Assertions.assertEquals(1, records.size());
        return records.get(0);
    }

    private JsonNode readData(MvcResult res) throws Exception {
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
    }
}
