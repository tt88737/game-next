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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Spec44ComprehensiveReportsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldServeAllSevenSpec44AnalyticsReports() throws Exception {
        String adminToken = loginAdmin();
        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate yesterday = today.minusDays(1);
        LocalDateTime now = today.atTime(12, 0);
        LocalDateTime yestTime = yesterday.atTime(12, 0);

        String channelCode = "ch_s44_" + suffix;
        jdbcTemplate.update(
                "INSERT INTO ops_channel (channel_code, channel_name, domain_url, ad_cost, status) VALUES (?, ?, ?, ?, 1)",
                channelCode, "Spec44渠道", "https://s44.example.com", new BigDecimal("500.00")
        );

        String acc1 = "s44u1_" + suffix;
        String acc2 = "s44u2_" + suffix;
        String testAcc = "s44t_" + suffix;
        Long u1 = registerMember(acc1, channelCode);
        Long u2 = registerMember(acc2, channelCode);
        Long uTest = registerMember(testAcc, channelCode);

        // 标记测试账号
        jdbcTemplate.update("UPDATE member_user SET is_test = 1 WHERE id = ?", uTest);

        // 同手机号异常关联（正式账号 u1 与 u2 同手机号）
        String dupPhone = "+86139" + String.format("%08d", System.currentTimeMillis() % 100000000L);
        jdbcTemplate.update("UPDATE member_user SET phone = ? WHERE id IN (?, ?)", dupPhone, u1, u2);

        // 充值（u1: 1000, u2: 500, uTest: 9999）
        jdbcTemplate.update(
                "INSERT INTO finance_recharge_order (order_no, user_id, amount, channel_name, status, create_time) VALUES (?, ?, ?, 'USDT', 1, ?)",
                "S44_R1_" + suffix, u1, new BigDecimal("1000.0000"), now
        );
        jdbcTemplate.update(
                "INSERT INTO finance_recharge_order (order_no, user_id, amount, channel_name, status, create_time) VALUES (?, ?, ?, 'USDT', 1, ?)",
                "S44_R2_" + suffix, u2, new BigDecimal("500.0000"), now
        );
        jdbcTemplate.update(
                "INSERT INTO finance_recharge_order (order_no, user_id, amount, channel_name, status, create_time) VALUES (?, ?, ?, 'USDT', 1, ?)",
                "S44_RT_" + suffix, uTest, new BigDecimal("9999.0000"), now
        );

        // 提现：u1 昨日首次已通过 100，今日第二次已通过 200；u2 今日首提已通过 300；今日另有 1 笔驳回 50
        jdbcTemplate.update(
                "INSERT INTO finance_withdraw_order (order_no, user_id, bank_card_id, bank_snapshot_json, amount, status, create_time) VALUES (?, ?, 1, '{}', ?, 1, ?)",
                "S44_W1_" + suffix, u1, new BigDecimal("100.0000"), yestTime
        );
        jdbcTemplate.update(
                "INSERT INTO finance_withdraw_order (order_no, user_id, bank_card_id, bank_snapshot_json, amount, status, create_time) VALUES (?, ?, 1, '{}', ?, 1, ?)",
                "S44_W2_" + suffix, u1, new BigDecimal("200.0000"), now
        );
        jdbcTemplate.update(
                "INSERT INTO finance_withdraw_order (order_no, user_id, bank_card_id, bank_snapshot_json, amount, status, create_time) VALUES (?, ?, 1, '{}', ?, 1, ?)",
                "S44_W3_" + suffix, u2, new BigDecimal("300.0000"), now
        );
        jdbcTemplate.update(
                "INSERT INTO finance_withdraw_order (order_no, user_id, bank_card_id, bank_snapshot_json, amount, status, create_time) VALUES (?, ?, 1, '{}', ?, 2, ?)",
                "S44_W4_" + suffix, u2, new BigDecimal("50.0000"), now
        );
        jdbcTemplate.update(
                "INSERT INTO finance_withdraw_order (order_no, user_id, bank_card_id, bank_snapshot_json, amount, status, create_time) VALUES (?, ?, 1, '{}', ?, 1, ?)",
                "S44_WT_" + suffix, uTest, new BigDecimal("8888.0000"), now
        );

        // 投注/试玩打码记录（u1 三方投注 400，u2 彩票有效投注 600）
        jdbcTemplate.update(
                "INSERT INTO game_third_round (round_order_no, user_id, game_code, provider_code, bet_amount, win_amount, outcome, status, create_time) VALUES (?, ?, 'AVIATOR', 'SPRIBE', ?, ?, 'LOSE', 1, ?)",
                "S44_T1_" + suffix, u1, new BigDecimal("400.0000"), BigDecimal.ZERO, now
        );
        jdbcTemplate.update(
                "INSERT INTO game_lottery_bet (order_no, user_id, game_kind, room_code, issue_no, play_code, bet_content, bet_amount, fee_amount, real_bet_amount, odds, win_amount, status, create_time) VALUES (?, ?, 'PK10', 'PK10_1M', 'I1', 'BIG', 'BIG', ?, ?, ?, 1.96, 0, 2, ?)",
                "S44_L1_" + suffix, u2, new BigDecimal("612.2449"), new BigDecimal("12.2449"), new BigDecimal("600.0000"), now
        );

        // 彩金支出（覆盖活动/VIP/洗码/返佣/优惠赠送）
        insertLedger(u1, "CHECK_IN", "S44_LG1_" + suffix, new BigDecimal("10.0000"), now);
        insertLedger(u1, "VIP_REWARD", "S44_LG2_" + suffix, new BigDecimal("20.0000"), now);
        insertLedger(u1, "WASH_REBATE", "S44_LG3_" + suffix, new BigDecimal("30.0000"), now);
        insertLedger(u1, "AGENT_REBATE", "S44_LG4_" + suffix, new BigDecimal("40.0000"), now);
        insertLedger(u1, "MANUAL_DISCOUNT", "S44_LG5_" + suffix, new BigDecimal("50.0000"), now);
        insertLedger(uTest, "CHECK_IN", "S44_LGT_" + suffix, new BigDecimal("999.0000"), now);

        // 保险箱流水
        jdbcTemplate.update(
                "INSERT INTO finance_safe_record (biz_no, user_id, record_type, amount, balance_after, remark, create_time) VALUES (?, ?, 'TRANSFER_IN', ?, ?, 'in', ?)",
                "S44_SI_" + suffix, u1, new BigDecimal("500.0000"), new BigDecimal("500.0000"), now
        );
        jdbcTemplate.update(
                "INSERT INTO finance_safe_record (biz_no, user_id, record_type, amount, balance_after, remark, create_time) VALUES (?, ?, 'TRANSFER_OUT', ?, ?, 'out', ?)",
                "S44_SO_" + suffix, u1, new BigDecimal("150.0000"), new BigDecimal("350.0000"), now
        );
        jdbcTemplate.update(
                "INSERT INTO finance_safe_record (biz_no, user_id, record_type, amount, balance_after, remark, create_time) VALUES (?, ?, 'INTEREST', ?, ?, 'int', ?)",
                "S44_SIN_" + suffix, u1, new BigDecimal("2.5000"), new BigDecimal("352.5000"), now
        );

        // 登录日志（u1 登录 2 次成功，u2 登录 1 次成功 + 1 次失败）
        jdbcTemplate.update(
                "INSERT INTO member_login_log (user_id, username, login_ip, user_agent, login_status, created_at) VALUES (?, ?, '10.0.0.1', 'JUnit', 'SUCCESS', ?)",
                u1, acc1, now
        );
        jdbcTemplate.update(
                "INSERT INTO member_login_log (user_id, username, login_ip, user_agent, login_status, created_at) VALUES (?, ?, '10.0.0.1', 'JUnit', 'SUCCESS', ?)",
                u1, acc1, now.plusMinutes(5)
        );
        jdbcTemplate.update(
                "INSERT INTO member_login_log (user_id, username, login_ip, user_agent, login_status, created_at) VALUES (?, ?, '10.0.0.2', 'JUnit', 'SUCCESS', ?)",
                u2, acc2, now
        );
        jdbcTemplate.update(
                "INSERT INTO member_login_log (user_id, username, login_ip, user_agent, login_status, created_at) VALUES (?, ?, '10.0.0.2', 'JUnit', 'FAIL', ?)",
                u2, acc2, now.plusMinutes(1)
        );

        String startStr = yesterday.toString();
        String endStr = today.toString();

        // 1. 首提报表
        JsonNode firstWithdraw = readData(mockMvc.perform(get("/api/v1/admin/report/first-withdraw")
                        .param("startDate", startStr)
                        .param("endDate", endStr)
                        .param("excludeTest", "true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn());
        JsonNode todayFw = findByStatDate(firstWithdraw, endStr);
        Assertions.assertNotNull(todayFw);
        Assertions.assertTrue(todayFw.get("firstWithdrawUsers").asLong() >= 1);
        Assertions.assertTrue(todayFw.get("firstWithdrawAmount").decimalValue().compareTo(new BigDecimal("300")) >= 0);

        // 2. 提现与打码
        JsonNode wt = readData(mockMvc.perform(get("/api/v1/admin/report/withdraw-turnover")
                        .param("startDate", startStr)
                        .param("endDate", endStr)
                        .param("excludeTest", "true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn());
        JsonNode todayWt = findByStatDate(wt, endStr);
        Assertions.assertNotNull(todayWt);
        Assertions.assertTrue(todayWt.get("totalCount").asLong() >= 3);
        Assertions.assertTrue(todayWt.get("approvedCount").asLong() >= 2);
        Assertions.assertTrue(todayWt.get("validBetTurnover").decimalValue().compareTo(new BigDecimal("1000")) >= 0);

        // 3. 系统赠送成本总览
        JsonNode rw = readData(mockMvc.perform(get("/api/v1/admin/report/reward-overview")
                        .param("startDate", startStr)
                        .param("endDate", endStr)
                        .param("excludeTest", "true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn());
        JsonNode todayRw = findByStatDate(rw, endStr);
        Assertions.assertNotNull(todayRw);
        Assertions.assertTrue(todayRw.get("activityAmount").decimalValue().compareTo(new BigDecimal("10")) >= 0);
        Assertions.assertTrue(todayRw.get("vipAmount").decimalValue().compareTo(new BigDecimal("20")) >= 0);
        Assertions.assertTrue(todayRw.get("washAmount").decimalValue().compareTo(new BigDecimal("30")) >= 0);
        Assertions.assertTrue(todayRw.get("rebateAmount").decimalValue().compareTo(new BigDecimal("40")) >= 0);
        Assertions.assertTrue(todayRw.get("discountAmount").decimalValue().compareTo(new BigDecimal("50")) >= 0);

        // 验证 excludeTest=false 时测试账号金额被计入
        JsonNode rwInclTest = readData(mockMvc.perform(get("/api/v1/admin/report/reward-overview")
                        .param("startDate", endStr)
                        .param("endDate", endStr)
                        .param("excludeTest", "false")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn());
        Assertions.assertTrue(
                rwInclTest.get(0).get("activityAmount").decimalValue()
                        .compareTo(todayRw.get("activityAmount").decimalValue().add(new BigDecimal("999"))) >= 0
        );

        // 4. 保险箱日报
        JsonNode safe = readData(mockMvc.perform(get("/api/v1/admin/report/safe-daily")
                        .param("startDate", startStr)
                        .param("endDate", endStr)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn());
        JsonNode todaySafe = findByStatDate(safe, endStr);
        Assertions.assertNotNull(todaySafe);
        Assertions.assertTrue(todaySafe.get("depositAmount").decimalValue().compareTo(new BigDecimal("500")) >= 0);
        Assertions.assertTrue(todaySafe.get("withdrawAmount").decimalValue().compareTo(new BigDecimal("150")) >= 0);
        Assertions.assertTrue(todaySafe.get("interestPaid").decimalValue().compareTo(new BigDecimal("2.5")) >= 0);

        // 5. LTV 生命周期（按渠道过滤）
        JsonNode ltv = readData(mockMvc.perform(get("/api/v1/admin/report/ltv-lifecycle")
                        .param("startDate", endStr)
                        .param("endDate", endStr)
                        .param("channelCode", channelCode)
                        .param("excludeTest", "true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn());
        Assertions.assertEquals(1, ltv.size());
        JsonNode ltvRow = ltv.get(0);
        Assertions.assertEquals(2L, ltvRow.get("registerCount").asLong());
        Assertions.assertEquals(2L, ltvRow.get("payingUsers").asLong());
        Assertions.assertEquals(0, ltvRow.get("totalRecharge").decimalValue().compareTo(new BigDecimal("1500")));
        Assertions.assertEquals(0, ltvRow.get("totalWithdraw").decimalValue().compareTo(new BigDecimal("600")));
        Assertions.assertEquals(0, ltvRow.get("netContribution").decimalValue().compareTo(new BigDecimal("900")));
        Assertions.assertEquals(0, ltvRow.get("arpu").decimalValue().compareTo(new BigDecimal("750.00")));

        // 6. 试玩转化与 ROI
        JsonNode trialRoi = readData(mockMvc.perform(get("/api/v1/admin/report/trial-roi")
                        .param("startDate", endStr)
                        .param("endDate", endStr)
                        .param("excludeTest", "true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn());
        JsonNode chRow = null;
        for (JsonNode item : trialRoi) {
            if (channelCode.equals(item.get("channelCode").asText())) {
                chRow = item;
                break;
            }
        }
        Assertions.assertNotNull(chRow);
        Assertions.assertEquals(1L, chRow.get("trialUsers").asLong());
        Assertions.assertEquals(2L, chRow.get("registerCount").asLong());
        Assertions.assertEquals(2L, chRow.get("firstDepositUsers").asLong());
        // ROI = (1500 - 500) / 500 * 100 = 200.00
        Assertions.assertEquals(0, chRow.get("roi").decimalValue().compareTo(new BigDecimal("200.00")));

        // 7. 登录活跃与同号排查
        JsonNode loginActive = readData(mockMvc.perform(get("/api/v1/admin/report/login-active")
                        .param("startDate", endStr)
                        .param("endDate", endStr)
                        .param("excludeTest", "true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn());
        JsonNode dailyStats = loginActive.get("dailyStats");
        Assertions.assertEquals(1, dailyStats.size());
        Assertions.assertTrue(dailyStats.get(0).get("dau").asLong() >= 2);
        Assertions.assertTrue(dailyStats.get(0).get("loginCount").asLong() >= 3);
        Assertions.assertTrue(dailyStats.get(0).get("failCount").asLong() >= 1);

        boolean foundDupPhone = false;
        for (JsonNode alert : loginActive.get("samePhoneAlerts")) {
            if (dupPhone.equals(alert.get("phone").asText())) {
                foundDupPhone = true;
                Assertions.assertEquals(2, alert.get("accountCount").asInt());
                break;
            }
        }
        Assertions.assertTrue(foundDupPhone, "应检测到同手机号关联账号");
    }

    private void insertLedger(Long userId, String bizType, String ledgerNo, BigDecimal delta, LocalDateTime time) {
        jdbcTemplate.update(
                "INSERT INTO finance_wallet_ledger (ledger_no, user_id, biz_type, biz_order_no, delta, balance_before, balance_after, remark, create_time) VALUES (?, ?, ?, ?, ?, 0, ?, 'spec44', ?)",
                ledgerNo, userId, bizType, ledgerNo, delta, delta, time
        );
    }

    private JsonNode findByStatDate(JsonNode list, String statDate) {
        for (JsonNode item : list) {
            if (statDate.equals(item.get("statDate").asText())) {
                return item;
            }
        }
        return null;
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

    private Long registerMember(String account, String channelCode) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "password", "Pass@1234",
                                "nickname", account,
                                "channelCode", channelCode
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res).get("userId").asLong();
    }

    private JsonNode readData(MvcResult res) throws Exception {
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
    }
}
