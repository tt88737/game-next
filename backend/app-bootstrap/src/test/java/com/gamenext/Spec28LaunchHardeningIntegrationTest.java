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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec28LaunchHardeningIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldEnforceNotifyLogsPermissionAndAdminIpWhitelist() throws Exception {
        String adminToken = loginAdmin("admin", "Admin@123");
        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);

        // 1. 验证 V26 菜单已挂载到财务管理下，且超级管理员可访问 /admin/finance/notify-logs
        MvcResult menusRes = mockMvc.perform(get("/api/v1/admin/auth/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String menusJson = menusRes.getResponse().getContentAsString();
        Assertions.assertTrue(menusJson.contains("/finance/notify-logs"));
        Assertions.assertTrue(menusJson.contains("finance:notify:list"));

        mockMvc.perform(get("/api/v1/admin/finance/notify-logs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 2. 创建无 finance:notify:list 权限的角色与管理员，验证 @PreAuthorize 拦截
        MvcResult roleRes = mockMvc.perform(post("/api/v1/admin/system/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roleCode", "S28_NO_NOTIFY_" + suffix,
                                "roleName", "Spec28受限角色_" + suffix,
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long roleId = readData(roleRes).asLong();

        String limitedUsername = "s28_op_" + suffix;
        mockMvc.perform(post("/api/v1/admin/system/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", limitedUsername,
                                "password", "OpPass@123",
                                "nickname", "受限运营",
                                "roleIds", List.of(roleId)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        String limitedToken = loginAdmin(limitedUsername, "OpPass@123");

        // 无权限时返回 403
        mockMvc.perform(get("/api/v1/admin/finance/notify-logs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + limitedToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));

        // 授予菜单 69 (finance:notify:list) 后可正常访问
        mockMvc.perform(put("/api/v1/admin/system/roles/" + roleId + "/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "menuIds", List.of(69)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/admin/finance/notify-logs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + limitedToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 3. 验证管理端 IP 白名单拦截逻辑
        String allowedIp = "198.51.100.88";
        String blockedIp = "203.0.113.50";
        String disabledIp = "198.51.100.1";
        Long disabledId = null;
        Long allowedId = null;

        try {
            // 仅存在 status=0 的停用记录时，默认放行所有 IP
            MvcResult disabledRes = mockMvc.perform(post("/api/v1/admin/system/ip-whitelist")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "ipAddress", disabledIp,
                                    "remark", "停用记录不触发拦截",
                                    "status", 0
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            disabledId = readData(disabledRes).asLong();

            mockMvc.perform(get("/api/v1/admin/finance/notify-logs")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .header("X-Forwarded-For", blockedIp))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            // 新增 status=1 的启用白名单记录后，非白名单 IP 访问 /api/v1/admin/** 返回 403
            MvcResult allowedRes = mockMvc.perform(post("/api/v1/admin/system/ip-whitelist")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "ipAddress", allowedIp,
                                    "remark", "Spec28白名单IP",
                                    "status", 1
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            allowedId = readData(allowedRes).asLong();

            // 非白名单 IP 访问管理端业务接口与登录接口均被拦截
            mockMvc.perform(get("/api/v1/admin/finance/notify-logs")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .header("X-Forwarded-For", blockedIp))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40300));

            mockMvc.perform(post("/api/v1/admin/auth/login")
                            .header("X-Forwarded-For", blockedIp)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "username", "admin",
                                    "password", "Admin@123"
                            ))))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40300));

            // 白名单 IP 正常放行
            mockMvc.perform(get("/api/v1/admin/finance/notify-logs")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .header("X-Forwarded-For", allowedIp))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            // 非管理端接口不受管理端 IP 白名单影响
            mockMvc.perform(get("/api/v1/health")
                            .header("X-Forwarded-For", blockedIp))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));
        } finally {
            if (allowedId != null) {
                mockMvc.perform(delete("/api/v1/admin/system/ip-whitelist/" + allowedId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                                .header("X-Forwarded-For", allowedIp))
                        .andExpect(status().isOk());
            }
            if (disabledId != null) {
                mockMvc.perform(delete("/api/v1/admin/system/ip-whitelist/" + disabledId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                                .header("X-Forwarded-For", allowedIp))
                        .andExpect(status().isOk());
            }
        }

        // 清空启用记录后恢复默认放行
        mockMvc.perform(get("/api/v1/admin/finance/notify-logs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .header("X-Forwarded-For", blockedIp))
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
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.get("data");
    }
}
