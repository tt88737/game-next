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
class SystemRefineIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldPassSystemRefineClosedLoopAndAntiLockoutGuards() throws Exception {
        String adminToken = loginAdmin("admin", "Admin@123");

        // ========== 1. 验证 V6 预置菜单已挂载到系统管理下 ==========
        MvcResult menusRes = mockMvc.perform(get("/api/v1/admin/auth/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String menusBody = menusRes.getResponse().getContentAsString();
        Assertions.assertTrue(menusBody.contains("/system/menus"));
        Assertions.assertTrue(menusBody.contains("/system/configs"));

        // ========== 2. 角色增删改、菜单权限分配与防自锁 ==========
        MvcResult createRoleRes = mockMvc.perform(post("/api/v1/admin/system/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roleCode", "OP_MANAGER",
                                "roleName", "运营专员",
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long opRoleId = readData(createRoleRes).asLong();

        // 编辑角色名称
        mockMvc.perform(put("/api/v1/admin/system/roles/" + opRoleId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roleName", "高级运营专员",
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 分配角色菜单权限（工作台 1、系统管理 2、菜单管理 33）
        mockMvc.perform(put("/api/v1/admin/system/roles/" + opRoleId + "/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("menuIds", List.of(1, 2, 33)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 查询角色已选菜单
        mockMvc.perform(get("/api/v1/admin/system/roles/" + opRoleId + "/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(3));

        // R5 防自锁：不允许禁用或删除内置超级管理员角色 (id=1)
        mockMvc.perform(put("/api/v1/admin/system/roles/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roleName", "超级管理员",
                                "status", 0
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        mockMvc.perform(delete("/api/v1/admin/system/roles/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        // ========== 3. 管理员新增、筛选、编辑、改密、启禁用与防自锁 ==========
        MvcResult createUserRes = mockMvc.perform(post("/api/v1/admin/system/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "op_user01",
                                "password", "Init@123",
                                "nickname", "运营一号",
                                "roleIds", List.of(opRoleId)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long opUserId = readData(createUserRes).asLong();

        // 筛选查询并检查 roleIds / roleNames
        mockMvc.perform(get("/api/v1/admin/system/users")
                        .param("username", "op_user01")
                        .param("status", "1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].roleIds[0]").value(opRoleId))
                .andExpect(jsonPath("$.data.records[0].roleNames[0]").value("高级运营专员"));

        // 编辑管理员昵称与角色
        mockMvc.perform(put("/api/v1/admin/system/users/" + opUserId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nickname", "运营一号-已改名",
                                "roleIds", List.of(opRoleId)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 删除已关联管理员的角色应被拦截
        mockMvc.perform(delete("/api/v1/admin/system/roles/" + opRoleId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        // 重置密码并用新密码登录，验证菜单权限仅包含分配的菜单
        mockMvc.perform(post("/api/v1/admin/system/users/" + opUserId + "/reset-password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("newPassword", "NewPass@123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        String opToken = loginAdmin("op_user01", "NewPass@123");
        MvcResult opMenusRes = mockMvc.perform(get("/api/v1/admin/auth/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + opToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andReturn();
        Assertions.assertTrue(opMenusRes.getResponse().getContentAsString().contains("/system/menus"));
        Assertions.assertFalse(opMenusRes.getResponse().getContentAsString().contains("/system/configs"));

        // 禁用管理员后无法登录，再启用恢复
        mockMvc.perform(post("/api/v1/admin/system/users/" + opUserId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "op_user01",
                                "password", "NewPass@123"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40300));

        mockMvc.perform(post("/api/v1/admin/system/users/" + opUserId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // R5 防自锁：不允许禁用超级管理员/当前登录管理员自身 (id=1)
        mockMvc.perform(post("/api/v1/admin/system/users/1/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        // ========== 4. 菜单树 CRUD 与子菜单删除拦截 ==========
        mockMvc.perform(get("/api/v1/admin/system/menus/tree")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(9));

        MvcResult parentMenuRes = mockMvc.perform(post("/api/v1/admin/system/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "parentId", 0,
                                "menuName", "测试目录",
                                "path", "/test-dir",
                                "component", "Layout",
                                "icon", "Folder",
                                "menuType", 1,
                                "sortOrder", 99,
                                "visible", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long parentMenuId = readData(parentMenuRes).asLong();

        MvcResult childMenuRes = mockMvc.perform(post("/api/v1/admin/system/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "parentId", parentMenuId,
                                "menuName", "测试子菜单",
                                "path", "/test-dir/item",
                                "component", "test/item/index",
                                "icon", "Document",
                                "permission", "test:item:list",
                                "menuType", 2,
                                "sortOrder", 1,
                                "visible", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long childMenuId = readData(childMenuRes).asLong();

        // 存在子菜单时删除父菜单必须被拦截
        mockMvc.perform(delete("/api/v1/admin/system/menus/" + parentMenuId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        // 编辑子菜单
        mockMvc.perform(put("/api/v1/admin/system/menus/" + childMenuId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "parentId", parentMenuId,
                                "menuName", "测试子菜单-改",
                                "path", "/test-dir/item",
                                "component", "test/item/index",
                                "icon", "Document",
                                "permission", "test:item:list",
                                "menuType", 2,
                                "sortOrder", 2,
                                "visible", 0
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 先删子菜单再删父菜单
        mockMvc.perform(delete("/api/v1/admin/system/menus/" + childMenuId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(delete("/api/v1/admin/system/menus/" + parentMenuId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // ========== 5. 系统参数查询、新增、重复键拦截与修改 ==========
        mockMvc.perform(get("/api/v1/admin/system/configs")
                        .param("keyword", "site_name")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].configValue").value("Game Next"));

        MvcResult createConfigRes = mockMvc.perform(post("/api/v1/admin/system/configs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "configKey", "custom_notice_switch",
                                "configName", "自定义公告开关",
                                "configValue", "on",
                                "configGroup", "general",
                                "remark", "集成测试新增"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long configId = readData(createConfigRes).asLong();

        // 重复 configKey 拦截
        mockMvc.perform(post("/api/v1/admin/system/configs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "configKey", "custom_notice_switch",
                                "configName", "重复键",
                                "configValue", "off"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40900));

        // 修改系统参数
        mockMvc.perform(put("/api/v1/admin/system/configs/" + configId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "configName", "自定义公告开关-已更新",
                                "configValue", "off",
                                "configGroup", "ops",
                                "remark", "已关闭"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/admin/system/configs")
                        .param("keyword", "custom_notice_switch")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records[0].configValue").value("off"))
                .andExpect(jsonPath("$.data.records[0].configGroup").value("ops"));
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
