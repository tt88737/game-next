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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GameConfigAlignIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldAlignGameCategoriesProvidersCatalogAndLotteryPlayOdds() throws Exception {
        String adminToken = loginAdmin();

        // 1. 验证 V10 菜单与预置种子
        MvcResult menusRes = mockMvc.perform(get("/api/v1/admin/auth/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String menusJson = readData(menusRes).toString();
        Assertions.assertTrue(menusJson.contains("/game/categories"));
        Assertions.assertTrue(menusJson.contains("/game/providers"));
        Assertions.assertTrue(menusJson.contains("/game/plays"));

        mockMvc.perform(get("/api/v1/admin/game/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(5));

        mockMvc.perform(get("/api/v1/admin/game/providers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(21));

        mockMvc.perform(get("/api/v1/admin/game/lottery/rooms")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(21));

        // 2. 大类 & 厂商 CRUD + 三方游戏目录校验与级联停用过滤
        MvcResult catRes = mockMvc.perform(post("/api/v1/admin/game/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryCode", "ARCADE",
                                "categoryName", "街机娱乐",
                                "iconUrl", "/assets/categories/arcade.png",
                                "sortOrder", 6,
                                "status", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long arcadeCatId = readData(catRes).asLong();

        MvcResult provRes = mockMvc.perform(post("/api/v1/admin/game/providers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "providerCode", "EVO_SIM",
                                "providerName", "Evolution",
                                "apiGateway", "https://api.evo.sim",
                                "merchantCode", "MCH_EVO_01",
                                "feeRate", "0.1000",
                                "sortOrder", 5,
                                "status", 1,
                                "remark", "真人与街机厂商"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long evoProvId = readData(provRes).asLong();

        // 非法 categoryCode 应被拦截
        mockMvc.perform(post("/api/v1/admin/game/third/catalog")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "gameCode", "INVALID_GAME",
                                "providerCode", "EVO_SIM",
                                "categoryCode", "NOT_EXISTS",
                                "gameName", "无效游戏",
                                "coverUrl", "",
                                "status", 1,
                                "sortOrder", 99
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40001));

        // 合法新增与编辑三方游戏
        MvcResult gameRes = mockMvc.perform(post("/api/v1/admin/game/third/catalog")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "gameCode", "CRAZY_TIME",
                                "providerCode", "EVO_SIM",
                                "categoryCode", "ARCADE",
                                "gameName", "Crazy Time",
                                "coverUrl", "/assets/games/crazy-time.png",
                                "status", 1,
                                "sortOrder", 10
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long crazyTimeId = readData(gameRes).asLong();

        mockMvc.perform(put("/api/v1/admin/game/third/catalog/" + crazyTimeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "gameCode", "CRAZY_TIME",
                                "providerCode", "EVO_SIM",
                                "categoryCode", "ARCADE",
                                "gameName", "Crazy Time Pro",
                                "coverUrl", "/assets/games/crazy-time-pro.png",
                                "status", 1,
                                "sortOrder", 10
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 注册 H5 玩家并加款
        MvcResult regRes = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", "alignplayer01",
                                "password", "Player@123",
                                "nickname", "配置测试玩家"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode regData = readData(regRes);
        String h5Token = regData.get("token").asText();
        Long userId = regData.get("userId").asLong();

        mockMvc.perform(post("/api/v1/admin/finance/manual-adjust")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", userId,
                                "adjustType", "ADD",
                                "amount", "1000.00",
                                "remark", "配置对齐测试初始资金"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // H5 /third/meta 与 /third/catalog 应包含 ARCADE / EVO / CRAZY_TIME
        String h5MetaStr = mockMvc.perform(get("/api/v1/h5/game/third/meta")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Assertions.assertTrue(h5MetaStr.contains("ARCADE"));
        Assertions.assertTrue(h5MetaStr.contains("EVO_SIM"));

        String h5CatStr = mockMvc.perform(get("/api/v1/h5/game/third/catalog")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Assertions.assertTrue(h5CatStr.contains("CRAZY_TIME"));

        // 停用大类 ARCADE -> H5 自动过滤掉 ARCADE 与 CRAZY_TIME
        mockMvc.perform(put("/api/v1/admin/game/categories/" + arcadeCatId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryCode", "ARCADE",
                                "categoryName", "街机娱乐",
                                "iconUrl", "/assets/categories/arcade.png",
                                "sortOrder", 6,
                                "status", 0
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        String h5CatAfterDisableCat = mockMvc.perform(get("/api/v1/h5/game/third/catalog")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Assertions.assertFalse(h5CatAfterDisableCat.contains("CRAZY_TIME"));

        // 恢复大类，停用厂商 EVO -> H5 自动过滤掉 CRAZY_TIME
        mockMvc.perform(put("/api/v1/admin/game/categories/" + arcadeCatId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryCode", "ARCADE",
                                "categoryName", "街机娱乐",
                                "iconUrl", "/assets/categories/arcade.png",
                                "sortOrder", 6,
                                "status", 1
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/admin/game/providers/" + evoProvId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "providerCode", "EVO_SIM",
                                "providerName", "Evolution",
                                "apiGateway", "https://api.evo.sim",
                                "merchantCode", "MCH_EVO_01",
                                "feeRate", "0.1000",
                                "sortOrder", 5,
                                "status", 0,
                                "remark", "停用测试"
                        ))))
                .andExpect(status().isOk());

        String h5CatAfterDisableProv = mockMvc.perform(get("/api/v1/h5/game/third/catalog")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Assertions.assertFalse(h5CatAfterDisableProv.contains("CRAZY_TIME"));

        // 3. 修改 WINGO COLOR GREEN_RED 赔率为 2.5000，限红 [10.00, 500.00]
        MvcResult playsRes = mockMvc.perform(get("/api/v1/admin/game/lottery/plays")
                        .param("gameKind", "WINGO")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode plays = readData(playsRes);
        Long greenRedPlayId = null;
        for (JsonNode p : plays) {
            if ("COLOR".equals(p.get("playCode").asText()) && "GREEN_RED".equals(p.get("betOption").asText())) {
                greenRedPlayId = p.get("id").asLong();
                break;
            }
        }
        Assertions.assertNotNull(greenRedPlayId);

        mockMvc.perform(put("/api/v1/admin/game/lottery/plays/" + greenRedPlayId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "playName", "颜色-绿/红",
                                "odds", "2.5000",
                                "minBet", "10.00",
                                "maxBet", "500.00",
                                "status", 1,
                                "sortOrder", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 校验 H5 /lottery/meta 实时返回新赔率与限红
        MvcResult lotteryMetaRes = mockMvc.perform(get("/api/v1/h5/game/lottery/meta")
                        .param("gameKind", "WINGO")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode metaPlays = readData(lotteryMetaRes).get("plays");
        boolean foundUpdated = false;
        for (JsonNode p : metaPlays) {
            if (p.get("id").asLong() == greenRedPlayId) {
                Assertions.assertEquals(0, new BigDecimal("2.5000").compareTo(p.get("odds").decimalValue()));
                Assertions.assertEquals(0, new BigDecimal("10.00").compareTo(p.get("minBet").decimalValue()));
                Assertions.assertEquals(0, new BigDecimal("500.00").compareTo(p.get("maxBet").decimalValue()));
                foundUpdated = true;
            }
        }
        Assertions.assertTrue(foundUpdated);

        // 获取当前 WinGo 103 期号
        MvcResult curRes = mockMvc.perform(get("/api/v1/h5/game/lottery/current")
                        .param("roomCode", "103")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode curData = readData(curRes);
        Long issueId = curData.get("issueId").asLong();
        String issueNo = curData.get("issueNo").asText();

        // 超限红拦截（小于 10 与大于 500）
        mockMvc.perform(post("/api/v1/h5/game/lottery/bet")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roomCode", "103",
                                "issueNo", issueNo,
                                "playCode", "COLOR",
                                "betContent", "GREEN",
                                "betAmount", "5.00"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40001));

        mockMvc.perform(post("/api/v1/h5/game/lottery/bet")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roomCode", "103",
                                "issueNo", issueNo,
                                "playCode", "COLOR",
                                "betContent", "GREEN",
                                "betAmount", "600.00"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40001));

        // 合法下注 100.00 GREEN，预设开 1 并立即开奖，校验按新赔率 2.5000 派奖 (98 * 2.5 = 245.0000)
        mockMvc.perform(post("/api/v1/h5/game/lottery/bet")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roomCode", "103",
                                "issueNo", issueNo,
                                "playCode", "COLOR",
                                "betContent", "GREEN",
                                "betAmount", "100.00"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/admin/game/lottery/issues/" + issueId + "/preset")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("presetResult", "1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/v1/admin/game/lottery/issues/" + issueId + "/draw-now")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        MvcResult myBetsRes = mockMvc.perform(get("/api/v1/h5/game/lottery/my-bets")
                        .param("gameKind", "WINGO")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode latestBet = readData(myBetsRes).get("records").get(0);
        Assertions.assertEquals(1, latestBet.get("status").asInt());
        Assertions.assertEquals(0, new BigDecimal("2.5000").compareTo(latestBet.get("odds").decimalValue()));
        Assertions.assertEquals(0, new BigDecimal("245.0000").compareTo(latestBet.get("winAmount").decimalValue()));

        // 恢复 WINGO COLOR GREEN_RED 默认赔率与限红，避免污染共享内存库中其他集成测试
        mockMvc.perform(put("/api/v1/admin/game/lottery/plays/" + greenRedPlayId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "playName", "颜色-绿/红",
                                "odds", "2.0000",
                                "minBet", "1.00",
                                "maxBet", "100000.00",
                                "status", 1,
                                "sortOrder", 1
                        ))))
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
