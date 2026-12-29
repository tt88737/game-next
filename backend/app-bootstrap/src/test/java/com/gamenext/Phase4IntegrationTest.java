package com.gamenext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.finance.entity.FinanceWallet;
import com.gamenext.finance.mapper.FinanceWalletMapper;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase4IntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FinanceWalletMapper walletMapper;

    @Test
    void shouldPassPhase4SafeActivityMallAndRaffleClosedLoop() throws Exception {
        // 1. 管理员登录 & 校验菜单（顶级菜单 9 个）
        String adminToken = loginAdmin();
        mockMvc.perform(get("/api/v1/admin/auth/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(9));

        // 2. H5 注册玩家并充值审核 1000.00（满足签到 >= 200 与首充 1000 档门槛）
        JsonNode regData = registerH5("p4player01", "Player@123", "Phase4玩家");
        String h5Token = regData.get("token").asText();
        Long userId = regData.get("userId").asLong();

        approveRecharge(h5Token, adminToken, "1000.00");
        BigDecimal walletAfterRecharge = getWalletBalance(userId);
        Assertions.assertEquals(0, new BigDecimal("1000.0000").compareTo(walletAfterRecharge));

        // ========== 用例 1：保险箱闭环（转入/日结利息/幂等/转出/流水） ==========
        // 低于 10.00 转入被拦截
        mockMvc.perform(post("/api/v1/h5/safe/transfer-in")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 5.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40001));

        // 转入 100.00 至保险箱
        mockMvc.perform(post("/api/v1/h5/safe/transfer-in")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 100.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/h5/safe/info")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.safeBalance").value(100.0))
                .andExpect(jsonPath("$.data.walletBalance").value(900.0))
                .andExpect(jsonPath("$.data.minTransferIn").value(10.0));

        // 触发日结利息（100 * 0.001 = +0.10 入主钱包）
        mockMvc.perform(post("/api/v1/admin/safe/settle-interest")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.settledCount").value(1));

        Assertions.assertEquals(0, new BigDecimal("900.1000").compareTo(getWalletBalance(userId)));

        // 二次日结幂等不重发
        mockMvc.perform(post("/api/v1/admin/safe/settle-interest")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.settledCount").value(0));

        Assertions.assertEquals(0, new BigDecimal("900.1000").compareTo(getWalletBalance(userId)));

        // 转出 50.00 回主钱包
        mockMvc.perform(post("/api/v1/h5/safe/transfer-out")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 50.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        Assertions.assertEquals(0, new BigDecimal("950.1000").compareTo(getWalletBalance(userId)));

        // 超额转出 80.00 被拦截
        mockMvc.perform(post("/api/v1/h5/safe/transfer-out")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 80.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50002));

        // 保险箱流水查询（H5 + Admin）
        mockMvc.perform(get("/api/v1/h5/safe/records")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records.length()").value(3));

        mockMvc.perform(get("/api/v1/admin/safe/records")
                        .param("memberAccount", "p4player01")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records.length()").value(3));

        // ========== 用例 2：签到 / 首充 / 转盘 / 锦标赛 / 新会员礼包 ==========
        // 2.1 每日签到（+10.00），二次拦截
        mockMvc.perform(get("/api/v1/h5/activity/check-in/info")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.claimedToday").value(false));

        mockMvc.perform(post("/api/v1/h5/activity/check-in/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.rewardAmount").value(10.0));

        mockMvc.perform(post("/api/v1/h5/activity/check-in/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40900));

        Assertions.assertEquals(0, new BigDecimal("960.1000").compareTo(getWalletBalance(userId)));

        // 2.2 首充礼包（首充 1000 -> +88.00），二次拦截
        mockMvc.perform(get("/api/v1/h5/activity/first-recharge/info")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.claimed").value(false))
                .andExpect(jsonPath("$.data.matchedGearNo").value(2));

        mockMvc.perform(post("/api/v1/h5/activity/first-recharge/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.rewardAmount").value(88.0));

        mockMvc.perform(post("/api/v1/h5/activity/first-recharge/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40900));

        Assertions.assertEquals(0, new BigDecimal("1048.1000").compareTo(getWalletBalance(userId)));

        // 2.3 幸运大转盘抽奖，二次拦截
        mockMvc.perform(get("/api/v1/h5/activity/turntable/info")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.remainingSpins").value(1));

        MvcResult spinRes = mockMvc.perform(post("/api/v1/h5/activity/turntable/spin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        BigDecimal spinReward = new BigDecimal(readData(spinRes).get("rewardAmount").asText());

        mockMvc.perform(post("/api/v1/h5/activity/turntable/spin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40900));

        BigDecimal walletAfterSpin = new BigDecimal("1048.1000").add(spinReward);
        Assertions.assertEquals(0, walletAfterSpin.compareTo(getWalletBalance(userId)));

        // 2.4 锦标赛报名 -> 下注 600.00 -> 实时累计积分与锦标赛排名
        mockMvc.perform(get("/api/v1/h5/activity/championship/list")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        mockMvc.perform(post("/api/v1/h5/activity/championship/1/apply")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 重复报名拦截
        mockMvc.perform(post("/api/v1/h5/activity/championship/1/apply")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40900));

        // 模拟三方游戏局下注 600.00（结果 LOSE，确保余额精确可控）
        String simReq = objectMapper.writeValueAsString(Map.of(
                "roundOrderNo", "P4RND001",
                "gameCode", "FORTUNE_TIGER",
                "betAmount", 600.00,
                "outcome", "LOSE"
        ));
        mockMvc.perform(post("/api/v1/h5/game/third/sim-round")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(simReq))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 校验锦标赛排行榜已实时累计 600.00
        mockMvc.perform(get("/api/v1/h5/activity/championship/1/ranks")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].userId").value(userId))
                .andExpect(jsonPath("$.data[0].betAmount").value(600.0));

        // 2.5 新会员礼包：申请第1档（500 -> +18.00）-> 审核通过 -> 领取
        mockMvc.perform(get("/api/v1/h5/activity/new-user/list")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalValidBet").value(600.0))
                .andExpect(jsonPath("$.data.items[0].status").value(0));

        MvcResult applyGiftRes = mockMvc.perform(post("/api/v1/h5/activity/new-user/apply")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"gearNo\": 1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long giftId = readData(applyGiftRes).get("id").asLong();

        // 重复申请拦截
        mockMvc.perform(post("/api/v1/h5/activity/new-user/apply")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"gearNo\": 1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40900));

        // 后台审核通过
        mockMvc.perform(post("/api/v1/admin/activity/new-user/" + giftId + "/pass")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"达标通过\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 二次审核拦截
        mockMvc.perform(post("/api/v1/admin/activity/new-user/" + giftId + "/pass")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50001));

        // H5 领取礼包 +18.00
        mockMvc.perform(post("/api/v1/h5/activity/new-user/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":" + giftId + ", \"gearNo\": 1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.rewardAmount").value(18.0));

        // 二次领取拦截
        mockMvc.perform(post("/api/v1/h5/activity/new-user/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":" + giftId + ", \"gearNo\": 1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50001));

        BigDecimal walletAfterGift = walletAfterSpin.subtract(new BigDecimal("600.00")).add(new BigDecimal("18.00"));
        Assertions.assertEquals(0, walletAfterGift.compareTo(getWalletBalance(userId)));

        // ========== 用例 3：积分商城兑换与夺宝 5/5 自动开奖 ==========
        // 3.1 积分账户已到账 600 分，且 H5 商品列表严禁泄露 presetCode
        mockMvc.perform(get("/api/v1/h5/mall/account")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.score").value(600));

        mockMvc.perform(get("/api/v1/h5/mall/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].presetCode").doesNotExist());

        // 3.2 实物兑换（商品 ID 1，消耗 10 积分，库存 50->49）-> 后台发货
        String exchangeReq = objectMapper.writeValueAsString(Map.of(
                "productId", 1,
                "quantity", 1,
                "receiverInfo", "张三 13800138000"
        ));
        MvcResult exRes = mockMvc.perform(post("/api/v1/h5/mall/exchange")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(exchangeReq))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long exchangeOrderId = readData(exRes).get("id").asLong();

        mockMvc.perform(post("/api/v1/admin/mall/orders/" + exchangeOrderId + "/ship")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 重复发货拦截
        mockMvc.perform(post("/api/v1/admin/mall/orders/" + exchangeOrderId + "/ship")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50001));

        // 3.3 夺宝购票（商品 ID 2：taskNum=5, scoreCost=10, prizeCash=50）：先买 2 票，再买 3 票触发 5/5 开奖
        mockMvc.perform(post("/api/v1/h5/mall/raffle/buy")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\": 2, \"quantity\": 2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.drawn").value(false))
                .andExpect(jsonPath("$.data.ticketCodes[0]").value("10001"))
                .andExpect(jsonPath("$.data.ticketCodes[1]").value("10002"));

        mockMvc.perform(post("/api/v1/h5/mall/raffle/buy")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\": 2, \"quantity\": 3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.drawn").value(true))
                .andExpect(jsonPath("$.data.winnerUserId").value(userId));

        // 夺宝开奖奖金 +50.00 已入主钱包
        BigDecimal finalExpectedWallet = walletAfterGift.add(new BigDecimal("50.00"));
        Assertions.assertEquals(0, finalExpectedWallet.compareTo(getWalletBalance(userId)));

        // 第 6 票超卖被拦截
        mockMvc.perform(post("/api/v1/h5/mall/raffle/buy")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\": 2, \"quantity\": 1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));

        // 剩余积分：600 - 10(兑换) - 50(5份夺宝) = 540
        mockMvc.perform(get("/api/v1/h5/mall/account")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.score").value(540));

        // Admin 管理端查询与创建接口验证（统一 PageResult 分页 & 筛选）
        mockMvc.perform(get("/api/v1/admin/activity/check-in/records")
                        .param("memberAccount", "p4player01")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records.length()").value(1));

        mockMvc.perform(get("/api/v1/admin/activity/new-user/records")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records.length()").value(1));

        mockMvc.perform(post("/api/v1/admin/activity/championship/create")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"测试锦标赛\",\"startTime\":\"2026-01-01T00:00:00\",\"endTime\":\"2027-01-01T00:00:00\",\"prizePool\":5000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/admin/activity/championship/list")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records.length()").value(2));

        mockMvc.perform(post("/api/v1/admin/mall/products/create")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"蓝牙耳机\",\"kind\":1,\"scoreCost\":20,\"stock\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/v1/admin/mall/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records.length()").value(6));
    }

    private String loginAdmin() throws Exception {
        String json = objectMapper.writeValueAsString(Map.of("username", "admin", "password", "Admin@123"));
        MvcResult res = mockMvc.perform(post("/api/v1/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res).get("token").asText();
    }

    private JsonNode registerH5(String account, String password, String nickname) throws Exception {
        String json = objectMapper.writeValueAsString(Map.of(
                "account", account,
                "password", password,
                "nickname", nickname
        ));
        MvcResult res = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res);
    }

    private void approveRecharge(String h5Token, String adminToken, String amount) throws Exception {
        String req = objectMapper.writeValueAsString(Map.of(
                "amount", amount,
                "channelName", "UPI-FAST",
                "remark", "Phase4充值"
        ));
        MvcResult res = mockMvc.perform(post("/api/v1/h5/finance/recharge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(req))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        Long orderId = readData(res).get("id").asLong();

        mockMvc.perform(post("/api/v1/admin/finance/recharge/" + orderId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"测试审核通过\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    private BigDecimal getWalletBalance(Long userId) {
        FinanceWallet wallet = walletMapper.selectById(userId);
        Assertions.assertNotNull(wallet);
        return wallet.getBalance();
    }

    private JsonNode readData(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("data");
    }
}
