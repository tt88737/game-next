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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ButtonRbacIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldEnforceButtonPermissionsAndReflectUpdatesImmediately() throws Exception {
        // 1. 超级管理员登录，验证返回 permissions 包含 *:*:*，菜单不含 menuType=3
        JsonNode adminLoginData = loginAdmin("admin", "Admin@123");
        String adminToken = adminLoginData.get("token").asText();
        Assertions.assertTrue(adminLoginData.get("permissions").toString().contains("*:*:*"));

        mockMvc.perform(get("/api/v1/admin/auth/permissions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0]").value("*:*:*"));

        MvcResult adminMenusRes = mockMvc.perform(get("/api/v1/admin/auth/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        assertNoButtonMenuInTree(readData(adminMenusRes));

        // 2. 创建普通管理员角色 AUDITOR，仅授予菜单查看权限（工作台1、系统管理2、系统参数34、财务管理7、人工调账11）
        //    不授予按钮权限 113 (system:config:edit) 与 116 (finance:wallet:adjust)
        MvcResult createRoleRes = mockMvc.perform(post("/api/v1/admin/system/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roleCode", "AUDITOR",
                                "roleName", "审计专员",
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long auditorRoleId = readData(createRoleRes).asLong();

        mockMvc.perform(put("/api/v1/admin/system/roles/" + auditorRoleId + "/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "menuIds", List.of(1, 2, 34, 7, 11)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 创建 AUDITOR 管理员账号
        mockMvc.perform(post("/api/v1/admin/system/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "auditor_01",
                                "password", "Audit@123",
                                "nickname", "审计员01",
                                "roleIds", List.of(auditorRoleId)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 3. 普通管理员登录，校验 menus 不含 menu_type=3，permissions 返回对应菜单权限
        JsonNode auditorLoginData = loginAdmin("auditor_01", "Audit@123");
        String auditorToken = auditorLoginData.get("token").asText();
        Assertions.assertTrue(auditorLoginData.get("permissions").toString().contains("system:config:list"));
        Assertions.assertFalse(auditorLoginData.get("permissions").toString().contains("system:config:edit"));

        MvcResult auditorMenusRes = mockMvc.perform(get("/api/v1/admin/auth/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + auditorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        assertNoButtonMenuInTree(readData(auditorMenusRes));

        MvcResult auditorPermsRes = mockMvc.perform(get("/api/v1/admin/auth/permissions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + auditorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String auditorPermsJson = auditorPermsRes.getResponse().getContentAsString();
        Assertions.assertTrue(auditorPermsJson.contains("system:config:list"));
        Assertions.assertFalse(auditorPermsJson.contains("system:config:edit"));
        Assertions.assertFalse(auditorPermsJson.contains("finance:wallet:adjust"));

        // 4. 无按钮权限时调用写接口应返回 403
        String updateConfigBody = objectMapper.writeValueAsString(Map.of(
                "configName", "站点名称",
                "configValue", "Game Next",
                "configGroup", "general",
                "remark", "平台展示名称"
        ));
        mockMvc.perform(put("/api/v1/admin/system/configs/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + auditorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateConfigBody))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/admin/finance/manual-adjust")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + auditorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", 1,
                                "adjustType", "ADD",
                                "amount", "10.0000",
                                "remark", "无权调账测试"
                        ))))
                .andExpect(status().isForbidden());

        // 5. 动态给 AUDITOR 分配 system:config:edit (menuId=113)，无需重新登录即可生效
        mockMvc.perform(put("/api/v1/admin/system/roles/" + auditorRoleId + "/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "menuIds", List.of(1, 2, 34, 7, 11, 113)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 无需重新登录，立即拥有 system:config:edit 且菜单树仍不包含 menuType=3
        MvcResult refreshedPermsRes = mockMvc.perform(get("/api/v1/admin/auth/permissions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + auditorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Assertions.assertTrue(refreshedPermsRes.getResponse().getContentAsString().contains("system:config:edit"));

        MvcResult refreshedMenusRes = mockMvc.perform(get("/api/v1/admin/auth/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + auditorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        assertNoButtonMenuInTree(readData(refreshedMenusRes));

        // 无需重新登录，再次调用 PUT /admin/system/configs/2（非白标受管参数 min_withdraw_amount）成功 (200)
        String safeUpdateBody = objectMapper.writeValueAsString(Map.of(
                "configName", "最低提现金额",
                "configValue", "100",
                "configGroup", "finance",
                "remark", "权限刷新测试"
        ));
        mockMvc.perform(put("/api/v1/admin/system/configs/2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + auditorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(safeUpdateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 而受保护的白标品牌参数 site_name (id=1) 会被拒绝 (40300)
        mockMvc.perform(put("/api/v1/admin/system/configs/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + auditorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateConfigBody))
                .andExpect(jsonPath("$.code").value(40300));

        // 仍未分配 finance:wallet:adjust，调账接口依然返回 403
        mockMvc.perform(post("/api/v1/admin/finance/manual-adjust")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + auditorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", 1,
                                "adjustType", "ADD",
                                "amount", "10.0000",
                                "remark", "仍无权调账测试"
                        ))))
                .andExpect(status().isForbidden());
    }

    private void assertNoButtonMenuInTree(JsonNode nodes) {
        if (nodes == null || !nodes.isArray()) {
            return;
        }
        for (JsonNode node : nodes) {
            Assertions.assertNotEquals(3, node.get("menuType").asInt(),
                    "菜单树不应包含 menu_type=3 的按钮节点: " + node);
            assertNoButtonMenuInTree(node.get("children"));
        }
    }

    private JsonNode loginAdmin(String username, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res);
    }

    private JsonNode readData(MvcResult result) throws Exception {
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.get("data");
    }
}
