package com.gamenext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.system.service.SysAuthService;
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

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuditSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SysAuthService sysAuthService;

    @Test
    void shouldRecordAuditLogsWithSensitiveMaskingAndEnforceLoginLockout() throws Exception {
        String adminToken = loginAdmin("admin", "Admin@123");

        // ========== 1. 验证 V8 预置操作日志菜单已挂载到系统管理下 ==========
        MvcResult menusRes = mockMvc.perform(get("/api/v1/admin/auth/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Assertions.assertTrue(menusRes.getResponse().getContentAsString().contains("/system/audit-logs"));

        // ========== 2. 新增并修改系统参数、新增并编辑用户与重置密码，验证审计落库与敏感字段脱敏 ==========
        MvcResult createConfigRes = mockMvc.perform(post("/api/v1/admin/system/configs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "configKey", "audit_test_key",
                                "configName", "审计测试参数",
                                "configValue", "init_val",
                                "configGroup", "general",
                                "remark", "审计集成测试"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long auditConfigId = readData(createConfigRes).asLong();

        mockMvc.perform(put("/api/v1/admin/system/configs/" + auditConfigId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .header("X-Forwarded-For", "203.0.113.10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "configName", "审计测试参数-已更新",
                                "configValue", "updated_val",
                                "configGroup", "general",
                                "remark", "审计集成测试更新"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult createUserRes = mockMvc.perform(post("/api/v1/admin/system/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "audit_tester",
                                "password", "InitPwd@123",
                                "nickname", "审计测试员",
                                "roleIds", List.of(1)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long testerId = readData(createUserRes).asLong();

        mockMvc.perform(put("/api/v1/admin/system/users/" + testerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nickname", "审计测试员-已更新",
                                "roleIds", List.of(1)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/admin/system/users/" + testerId + "/reset-password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "newPassword", "ResetSecret@999"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 查询审计日志：应能查到修改系统参数、编辑用户、重置密码与管理员登录记录
        MvcResult auditLogsRes = mockMvc.perform(get("/api/v1/admin/system/audit-logs")
                        .param("pageNo", "1")
                        .param("pageSize", "20")
                        .param("operatorName", "admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();

        JsonNode records = readData(auditLogsRes).get("records");
        Assertions.assertTrue(records.isArray() && records.size() >= 4);

        boolean foundUpdateConfig = false;
        boolean foundUpdateUser = false;
        boolean foundResetPwd = false;
        boolean foundLogin = false;

        for (JsonNode item : records) {
            String action = item.get("action").asText("");
            String params = item.get("requestParams").asText("");
            if ("修改系统参数".equals(action)) {
                foundUpdateConfig = true;
                Assertions.assertEquals(String.valueOf(auditConfigId), item.get("targetId").asText());
                Assertions.assertEquals("203.0.113.10", item.get("clientIp").asText());
            } else if ("修改管理员信息".equals(action)) {
                foundUpdateUser = true;
                Assertions.assertEquals(String.valueOf(testerId), item.get("targetId").asText());
            } else if ("重置管理员密码".equals(action)) {
                foundResetPwd = true;
                Assertions.assertFalse(params.contains("ResetSecret@999"), "重置密码明文不可落库");
                Assertions.assertTrue(params.contains("***"), "重置密码应脱敏为 ***");
            } else if ("管理员登录".equals(action)) {
                foundLogin = true;
                Assertions.assertFalse(params.contains("Admin@123"), "登录密码明文不可落库");
                Assertions.assertTrue(params.contains("***"), "登录密码应脱敏为 ***");
            }
        }

        Assertions.assertTrue(foundUpdateConfig, "应记录修改系统参数审计日志");
        Assertions.assertTrue(foundUpdateUser, "应记录修改管理员信息审计日志");
        Assertions.assertTrue(foundResetPwd, "应记录重置管理员密码审计日志");
        Assertions.assertTrue(foundLogin, "应记录管理员登录审计日志");

        // ========== 3. 验证管理员登录连续失败 5 次后第 6 次即使正确密码也被锁定拦截 ==========
        try {
            for (int i = 0; i < 5; i++) {
                mockMvc.perform(post("/api/v1/admin/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of(
                                        "username", "audit_tester",
                                        "password", "WrongPwd@" + i
                                ))))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.code").value(40100));
            }

            // 第 6 次使用正确密码也应被限流锁定拦截
            mockMvc.perform(post("/api/v1/admin/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "username", "audit_tester",
                                    "password", "ResetSecret@999"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(40300))
                    .andExpect(jsonPath("$.message").value("登录失败次数过多，请 15 分钟后再试"));
        } finally {
            // 清理锁定键，避免影响后续测试
            sysAuthService.clearLoginFailures("audit_tester");
        }

        // 清理后应可正常登录
        String testerToken = loginAdmin("audit_tester", "ResetSecret@999");
        Assertions.assertFalse(testerToken.isBlank());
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
