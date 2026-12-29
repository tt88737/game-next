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
class Spec29AdminProfileIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldAllowNormalAdminManageOwnProfilePasswordAndTotp() throws Exception {
        // 1. 未登录访问 /profile 返回 401
        mockMvc.perform(get("/api/v1/admin/auth/profile"))
                .andExpect(status().isUnauthorized());

        String superToken = loginAdmin("admin", "Admin@123", null).get("token").asText();
        Assertions.assertFalse(superToken.isBlank());

        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);
        String roleCode = "PROFILE_VIEWER_" + suffix;
        String username = "profile_op_" + suffix;

        // 2. 创建无 system:user:* 权限的普通角色和普通管理员
        MvcResult roleRes = mockMvc.perform(post("/api/v1/admin/system/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roleCode", roleCode,
                                "roleName", "普通客服_" + suffix,
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long roleId = readData(roleRes).asLong();

        MvcResult userRes = mockMvc.perform(post("/api/v1/admin/system/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", "Admin@123",
                                "nickname", "初始昵称",
                                "roleIds", List.of(roleId)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long userId = readData(userRes).asLong();

        try {
            // 3. 普通管理员登录，确认没有 system:user:list 权限（访问需权限接口返回 403）
            String userToken = loginAdmin(username, "Admin@123", null).get("token").asText();
            Assertions.assertFalse(userToken.isBlank());

            mockMvc.perform(get("/api/v1/admin/system/users/google-auth-switch")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                    .andExpect(status().isForbidden());

            // 4. GET /api/v1/admin/auth/profile 返回本人完整资料
            MvcResult profileRes = mockMvc.perform(get("/api/v1/admin/auth/profile")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            JsonNode profile = readData(profileRes);
            Assertions.assertEquals(userId.longValue(), profile.get("id").asLong());
            Assertions.assertEquals(username, profile.get("username").asText());
            Assertions.assertEquals("初始昵称", profile.get("nickname").asText());
            Assertions.assertTrue(profile.get("roles").toString().contains("普通客服_" + suffix));
            Assertions.assertFalse(profile.get("totpBound").asBoolean());
            Assertions.assertFalse(profile.get("totpEnabled").asBoolean());
            Assertions.assertFalse(profile.get("createTime").asText().isBlank());

            // 5. PUT /api/v1/admin/auth/profile 修改昵称（空昵称拒绝，正常昵称成功并持久化）
            mockMvc.perform(put("/api/v1/admin/auth/profile")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("nickname", "   "))))
                    .andExpect(status().isBadRequest());

            MvcResult updateProfileRes = mockMvc.perform(put("/api/v1/admin/auth/profile")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("nickname", "新昵称_" + suffix))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            Assertions.assertEquals("新昵称_" + suffix, readData(updateProfileRes).get("nickname").asText());

            // 6. PUT /api/v1/admin/auth/password 修改密码（原密码错误拒绝、新密码过短拒绝、正确修改后可新密码登录）
            mockMvc.perform(put("/api/v1/admin/auth/password")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "oldPassword", "WrongPass@1",
                                    "newPassword", "NewPass@456"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(50000));

            mockMvc.perform(put("/api/v1/admin/auth/password")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "oldPassword", "Admin@123",
                                    "newPassword", "123"
                            ))))
                    .andExpect(status().isBadRequest());

            mockMvc.perform(put("/api/v1/admin/auth/password")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "oldPassword", "Admin@123",
                                    "newPassword", "NewPass@456"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            // 旧密码登录失败，新密码登录成功
            mockMvc.perform(post("/api/v1/admin/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "username", username,
                                    "password", "Admin@123"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(40100));

            String newToken = loginAdmin(username, "NewPass@456", null).get("token").asText();
            Assertions.assertFalse(newToken.isBlank());

            // 7. 自助 2FA 全流程：未绑定直接开启被拒绝 -> setup -> enable -> 登录校验 2FA -> status 开关
            mockMvc.perform(put("/api/v1/admin/auth/totp/status")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + newToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("enabled", true))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(50000));

            MvcResult setupRes = mockMvc.perform(post("/api/v1/admin/auth/totp/setup")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + newToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            JsonNode setupData = readData(setupRes);
            String secret = setupData.get("secret").asText();
            String otpauthUrl = setupData.get("otpauthUrl").asText();
            Assertions.assertFalse(secret.isBlank());
            Assertions.assertTrue(otpauthUrl.startsWith("otpauth://totp/"));

            // setup 后 totpBound=true, totpEnabled=false
            MvcResult afterSetupProfile = mockMvc.perform(get("/api/v1/admin/auth/profile")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + newToken))
                    .andExpect(status().isOk())
                    .andReturn();
            Assertions.assertTrue(readData(afterSetupProfile).get("totpBound").asBoolean());
            Assertions.assertFalse(readData(afterSetupProfile).get("totpEnabled").asBoolean());

            // 错误 TOTP 码启用被拒绝
            mockMvc.perform(post("/api/v1/admin/auth/totp/enable")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + newToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("code", "000000"))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(40001));

            // 正确 TOTP 码启用成功
            mockMvc.perform(post("/api/v1/admin/auth/totp/enable")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + newToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "code", TotpUtils.generateCurrentCode(secret)
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            // 启用后登录需校验 TOTP
            JsonNode needCodeResp = loginAdmin(username, "NewPass@456", null);
            Assertions.assertTrue(needCodeResp.get("needTotpCode").asBoolean());
            Assertions.assertTrue(needCodeResp.get("token").isNull());

            JsonNode totpLoginResp = loginAdmin(username, "NewPass@456", TotpUtils.generateCurrentCode(secret));
            Assertions.assertFalse(totpLoginResp.get("token").asText().isBlank());

            // 关闭本人 2FA -> 无需 TOTP 码即可登录 -> 重新开启本人 2FA
            mockMvc.perform(put("/api/v1/admin/auth/totp/status")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + newToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("enabled", false))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            JsonNode directLoginResp = loginAdmin(username, "NewPass@456", null);
            Assertions.assertFalse(directLoginResp.get("token").asText().isBlank());

            mockMvc.perform(put("/api/v1/admin/auth/totp/status")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + newToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("enabled", true))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            MvcResult finalProfile = mockMvc.perform(get("/api/v1/admin/auth/profile")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + newToken))
                    .andExpect(status().isOk())
                    .andReturn();
            Assertions.assertTrue(readData(finalProfile).get("totpBound").asBoolean());
            Assertions.assertTrue(readData(finalProfile).get("totpEnabled").asBoolean());

            // 8. 校验审计日志已记录
            Integer auditCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM sys_audit_log WHERE operator_name = ? AND module = '个人中心'",
                    Integer.class,
                    username
            );
            Assertions.assertNotNull(auditCount);
            Assertions.assertTrue(auditCount >= 4);
        } finally {
            jdbcTemplate.update("DELETE FROM sys_audit_log WHERE operator_name = ?", username);
            jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", userId);
            jdbcTemplate.update("DELETE FROM sys_role WHERE id = ?", roleId);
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

    private JsonNode readData(MvcResult res) throws Exception {
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
    }
}
