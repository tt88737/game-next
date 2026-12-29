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
class Spec24MemberOpsDynamicI18nIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldSupportMemberGroupVisitOpsCustomerServiceAndDynamicI18n() throws Exception {
        String superToken = loginAdmin("admin", "Admin@123");
        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);

        // 1. 校验 V22 菜单与按钮权限
        MvcResult treeRes = mockMvc.perform(get("/api/v1/admin/system/menus/tree")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String treeJson = readData(treeRes).toString();
        Assertions.assertTrue(treeJson.contains("member:group:list"));
        Assertions.assertTrue(treeJson.contains("member:group:save"));
        Assertions.assertTrue(treeJson.contains("ops:cs:list"));
        Assertions.assertTrue(treeJson.contains("ops:cs:save"));
        Assertions.assertTrue(treeJson.contains("system:i18n:list"));
        Assertions.assertTrue(treeJson.contains("system:i18n:save"));

        // 2. R1: 会员分组与回访
        MvcResult groupsRes = mockMvc.perform(get("/api/v1/admin/member/groups")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Assertions.assertTrue(readData(groupsRes).size() >= 3);

        // 新增自定义分组
        String groupName = "测试分组_" + suffix;
        MvcResult createGroupRes = mockMvc.perform(post("/api/v1/admin/member/groups")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "groupName", groupName,
                                "remark", "Spec24测试分组",
                                "sortOrder", 10,
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long newGroupId = readData(createGroupRes).asLong();

        // 注册 H5 会员并绑定至新分组
        String memberName = "s24_u_" + suffix;
        JsonNode memberNode = registerH5(memberName, "10.24.24.1");
        long userId = memberNode.get("userId").asLong();

        mockMvc.perform(put("/api/v1/admin/member/users/" + userId + "/group")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("groupId", newGroupId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 按 groupId 筛选会员列表，验证 groupId 与 groupName
        mockMvc.perform(get("/api/v1/admin/member/page")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .param("groupId", String.valueOf(newGroupId))
                        .param("account", memberName))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].groupId").value(newGroupId))
                .andExpect(jsonPath("$.data.records[0].groupName").value(groupName));

        // 已有会员绑定时拒绝删除分组
        MvcResult delFailRes = mockMvc.perform(delete("/api/v1/admin/member/groups/" + newGroupId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andReturn();
        Assertions.assertNotEquals(0, objectMapper.readTree(delFailRes.getResponse().getContentAsString()).get("code").asInt());

        // 调整回默认分组 1 后可正常删除
        mockMvc.perform(put("/api/v1/admin/member/users/" + userId + "/group")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("groupId", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(delete("/api/v1/admin/member/groups/" + newGroupId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 登记并查询会员回访记录
        mockMvc.perform(post("/api/v1/admin/member/visits")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", userId,
                                "visitResult", "已接通",
                                "remark", "首充引导完成"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/admin/member/visits")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .param("username", memberName)
                        .param("page", "1")
                        .param("size", "15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records[0].username").value(memberName))
                .andExpect(jsonPath("$.data.records[0].visitResult").value("已接通"))
                .andExpect(jsonPath("$.data.records[0].operatorName").value("admin"));

        // 3. R2: 公告类型扩展与多客服分流
        String popupTitle = "弹窗活动_" + suffix;
        String marqueeTitle = "跑马灯通知_" + suffix;
        MvcResult popupCreateRes = mockMvc.perform(post("/api/v1/admin/ops/notices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", popupTitle,
                                "content", "首充送豪礼",
                                "noticeType", "POPUP_IMAGE",
                                "imageUrl", "https://cdn.example.com/popup.png",
                                "status", 1,
                                "sortOrder", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long popupNoticeId = readData(popupCreateRes).asLong();

        // 更新公告验证 PUT /api/v1/admin/ops/notices/{id}
        String updatedPopupImage = "https://cdn.example.com/popup-v2.png";
        mockMvc.perform(put("/api/v1/admin/ops/notices/" + popupNoticeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", popupTitle + "_v2",
                                "content", "首充送豪礼升级版",
                                "noticeType", "POPUP_IMAGE",
                                "imageUrl", updatedPopupImage,
                                "status", 1,
                                "sortOrder", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/admin/ops/notices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", marqueeTitle,
                                "content", "系统升级维护通知",
                                "noticeType", "MARQUEE",
                                "status", 1,
                                "sortOrder", 2
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult h5NoticesRes = mockMvc.perform(get("/api/v1/h5/ops/notices"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String h5NoticesJson = readData(h5NoticesRes).toString();
        Assertions.assertTrue(h5NoticesJson.contains("POPUP_IMAGE"));
        Assertions.assertTrue(h5NoticesJson.contains(popupTitle + "_v2"));
        Assertions.assertTrue(h5NoticesJson.contains(updatedPopupImage));
        Assertions.assertTrue(h5NoticesJson.contains("MARQUEE"));

        // 多客服 CRUD 与 H5 查询
        MvcResult csSaveRes = mockMvc.perform(post("/api/v1/admin/ops/customer-services")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "groupName", "财务专线",
                                "serviceName", "Line客服_" + suffix,
                                "channelType", "LINE",
                                "contactUrl", "https://line.me/ti/p/test",
                                "sortOrder", 3,
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long csId = readData(csSaveRes).asLong();

        mockMvc.perform(get("/api/v1/admin/ops/customer-services")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .param("channelType", "LINE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].channelType").value("LINE"));

        // H5 公开访问多客服列表（无需 Token）
        MvcResult h5CsRes = mockMvc.perform(get("/api/v1/h5/ops/customer-services"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Assertions.assertTrue(readData(h5CsRes).toString().contains("Line客服_" + suffix));

        // 删除刚创建的客服
        mockMvc.perform(delete("/api/v1/admin/ops/customer-services/" + csId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 4. R3: 动态多语言词条库与 H5 public config 合并
        String msgKey = "custom.banner_" + suffix;
        MvcResult i18nSaveRes = mockMvc.perform(post("/api/v1/admin/system/i18n")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "msgKey", msgKey,
                                "zhCn", "热更新中文标题",
                                "enUs", "Hot Reload English Title",
                                "moduleName", "home"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long i18nId = readData(i18nSaveRes).asLong();

        mockMvc.perform(get("/api/v1/admin/system/i18n")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .param("keyword", msgKey)
                        .param("moduleName", "home")
                        .param("page", "1")
                        .param("size", "15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1));

        // H5 public config 校验 i18nOverrides
        mockMvc.perform(get("/api/v1/h5/public/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.i18nOverrides.zhCn['" + msgKey + "']").value("热更新中文标题"))
                .andExpect(jsonPath("$.data.i18nOverrides.enUs['" + msgKey + "']").value("Hot Reload English Title"))
                .andExpect(jsonPath("$.data.i18nOverrides.zhCn['home.welcomeTitle']").value("欢迎来到娱乐中心"));

        // 删除测试词条
        mockMvc.perform(delete("/api/v1/admin/system/i18n/" + i18nId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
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

    private JsonNode registerH5(String account, String ip) throws Exception {
        mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "password", "User@123456",
                                "nickname", account
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult loginRes = mockMvc.perform(post("/api/v1/h5/auth/login")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "password", "User@123456"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(loginRes);
    }

    private JsonNode readData(MvcResult result) throws Exception {
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.get("data");
    }
}
