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

import java.math.BigDecimal;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec47LandingPagesIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldSupportLandingPageTemplatesAndSitePartners() throws Exception {
        String adminToken = loginAdmin();
        String suffix = String.valueOf(System.currentTimeMillis() % 100000);
        String pageCode = "lp-test-" + suffix;

        // 1. 校验预置 3 套落地页模板存在
        MvcResult seededRes = mockMvc.perform(get("/api/v1/admin/ops/landing-pages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Assertions.assertTrue(readData(seededRes).size() >= 3);

        // 2. 新增落地页模板
        MvcResult createLpRes = mockMvc.perform(post("/api/v1/admin/ops/landing-pages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "pageCode", pageCode,
                                "pageName", "测试仿商店落地页",
                                "templateType", "APP_STORE_IMITATION",
                                "channelCode", "default",
                                "title", "Game Next 测试版",
                                "subtitle", "高转化投放测试",
                                "ratingScore", 4.8,
                                "ctaText", "立即安装",
                                "targetUrl", "/login?tab=register&channel=default",
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long lpId = readData(createLpRes).asLong();

        // 3. 免登录访问落地页（pv_count 原子 +1）与点击埋点（click_count 原子 +1）
        mockMvc.perform(get("/api/v1/h5/public/landing/" + pageCode))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.pageCode").value(pageCode))
                .andExpect(jsonPath("$.data.pvCount").value(1))
                .andExpect(jsonPath("$.data.clickCount").value(0))
                .andExpect(jsonPath("$.data.sharePath").value("/lp/" + pageCode));

        mockMvc.perform(get("/api/v1/h5/public/landing/" + pageCode))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.pvCount").value(2));

        MvcResult clickRes = mockMvc.perform(post("/api/v1/h5/public/landing/" + pageCode + "/click"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.clickCount").value(1))
                .andReturn();
        BigDecimal ctr = readData(clickRes).get("ctrPercent").decimalValue();
        Assertions.assertEquals(0, new BigDecimal("50.00").compareTo(ctr));

        // 4. 合作伙伴徽标 CRUD 与免登录查询
        MvcResult createPartnerRes = mockMvc.perform(post("/api/v1/admin/ops/site-partners")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Partner-" + suffix,
                                "logoUrl", "/assets/games/aviator.svg",
                                "linkUrl", "https://partner.gamenext.example",
                                "sortOrder", 9,
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long partnerId = readData(createPartnerRes).asLong();

        mockMvc.perform(get("/api/v1/admin/ops/site-partners")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("name", "Partner-" + suffix))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(1));

        MvcResult pubPartnersRes = mockMvc.perform(get("/api/v1/h5/public/partners"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        boolean foundPartner = false;
        for (JsonNode p : readData(pubPartnersRes)) {
            if (("Partner-" + suffix).equals(p.get("name").asText())) {
                foundPartner = true;
                break;
            }
        }
        Assertions.assertTrue(foundPartner, "免登录合作伙伴列表应包含新增启用记录");

        // 5. 删除测试数据
        mockMvc.perform(delete("/api/v1/admin/ops/site-partners/" + partnerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(delete("/api/v1/admin/ops/landing-pages/" + lpId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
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

    private JsonNode readData(MvcResult res) throws Exception {
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
    }
}
