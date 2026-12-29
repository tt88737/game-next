package com.gamenext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "game-next.otp.enforce=true")
class Spec25NotifyOtpIntegrationTest {

    private static final Pattern OTP_PATTERN = Pattern.compile("\\b(\\d{6})\\b");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldDispatchRealNotifyAndEnforceOtpOnBindAndForgetPassword() throws Exception {
        String adminToken = loginAdmin();
        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();
        server.createContext("/bot123456:REAL-BOT-TOKEN-999/sendMessage", exchange -> {
            byte[] resp = "{\"ok\":true,\"result\":{\"message_id\":98765}}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, resp.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(resp);
            }
        });
        server.createContext("/sms/send", exchange -> {
            byte[] resp = "{\"messageId\":\"sms-msg-1001\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, resp.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(resp);
            }
        });
        server.createContext("/sms/fail", exchange -> {
            byte[] resp = "{\"error\":\"upstream error\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(500, resp.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(resp);
            }
        });
        server.start();

        try {
            // 1. 保存 TG_BOT 通道并验证密钥掩码脱敏与保留未改动掩码
            String tgConfig = objectMapper.writeValueAsString(Map.of(
                    "botToken", "123456:REAL-BOT-TOKEN-999",
                    "apiBase", "http://127.0.0.1:" + port,
                    "defaultChatId", "@ops_room"
            ));
            mockMvc.perform(post("/api/v1/admin/system/notify-channels")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "id", 3L,
                                    "channelType", "TG_BOT",
                                    "channelName", "Telegram Bot 通道",
                                    "endpointConfig", tgConfig,
                                    "status", 1
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            MvcResult listRes = mockMvc.perform(get("/api/v1/admin/system/notify-channels")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn();
            String maskedTgConfig = null;
            for (JsonNode ch : readData(listRes)) {
                if (ch.get("id").asLong() == 3L) {
                    maskedTgConfig = ch.get("endpointConfig").asText();
                }
            }
            Assertions.assertNotNull(maskedTgConfig);
            Assertions.assertFalse(maskedTgConfig.contains("REAL-BOT-TOKEN-999"), "密钥不应明文返回");
            Assertions.assertTrue(maskedTgConfig.contains("****"), "密钥应掩码脱敏");

            // 用掩码后的配置再次保存，应保留原始 botToken
            mockMvc.perform(post("/api/v1/admin/system/notify-channels")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "id", 3L,
                                    "channelType", "TG_BOT",
                                    "channelName", "Telegram Bot 通道",
                                    "endpointConfig", maskedTgConfig,
                                    "status", 1
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            String storedToken = jdbcTemplate.queryForObject(
                    "SELECT endpoint_config FROM sys_notify_channel WHERE id = 3", String.class);
            Assertions.assertNotNull(storedToken);
            Assertions.assertTrue(storedToken.contains("123456:REAL-BOT-TOKEN-999"), "未改动掩码保存应保留原密钥");

            // 2. 真实测试发送 TG_BOT 并核验 sys_notify_log 扩展字段
            mockMvc.perform(post("/api/v1/admin/system/notify-channels/test")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "channelType", "TG_BOT",
                                    "target", "10086",
                                    "content", "TG 真实发送测试"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.sendStatus").value("SUCCESS"))
                    .andExpect(jsonPath("$.data.providerMsgId").value("98765"))
                    .andExpect(jsonPath("$.data.channelId").value(3))
                    .andExpect(jsonPath("$.data.bizType").value("TEST"));

            // 3. 配置 custom_http SMS 通道：先验证失败记录 FAIL + errorMsg，再切换成功端点
            mockMvc.perform(post("/api/v1/admin/system/notify-channels")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "id", 1L,
                                    "channelType", "SMS",
                                    "channelName", "HTTP 短信通道",
                                    "endpointConfig", objectMapper.writeValueAsString(Map.of(
                                            "provider", "custom_http",
                                            "url", "http://127.0.0.1:" + port + "/sms/fail",
                                            "apiKey", "secret-sms-key-001"
                                    )),
                                    "status", 1
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            mockMvc.perform(post("/api/v1/admin/system/notify-channels/test")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "channelType", "SMS",
                                    "target", "1390000" + suffix,
                                    "content", "失败测试"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.sendStatus").value("FAIL"))
                    .andExpect(jsonPath("$.data.errorMsg").isNotEmpty());

            // 切换为成功短信端点
            mockMvc.perform(post("/api/v1/admin/system/notify-channels")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "id", 1L,
                                    "channelType", "SMS",
                                    "channelName", "HTTP 短信通道",
                                    "endpointConfig", objectMapper.writeValueAsString(Map.of(
                                            "provider", "custom_http",
                                            "url", "http://127.0.0.1:" + port + "/sms/send",
                                            "apiKey", "secret-sms-key-001"
                                    )),
                                    "status", 1
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            // 4. 注册会员并验证 OTP 强制校验 + 60s 冷却 + 一次性消费
            String account = "otpuser" + suffix;
            String phone = "137" + String.format("%08d", Long.parseLong(suffix) % 100000000L);
            String h5Token = register(account, "Pass@1234", "OtpUser").get("token").asText();

            // 缺少 OTP 时绑定手机应被拒绝
            mockMvc.perform(post("/api/v1/h5/member/bind-contact")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("phone", phone))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(40001));

            // 登录态发送绑定验证码
            mockMvc.perform(post("/api/v1/h5/member/send-otp")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "scene", "BIND_CONTACT",
                                    "target", phone
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            // 60s 冷却期内重复发送应被拒绝
            mockMvc.perform(post("/api/v1/h5/member/send-otp")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "scene", "BIND_CONTACT",
                                    "target", phone
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(50000));

            String bindOtp = extractLatestOtp(phone, "OTP_BIND_CONTACT");

            // 错误 OTP 被拒绝
            mockMvc.perform(post("/api/v1/h5/member/bind-contact")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "phone", phone,
                                    "otpCode", "000000"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(40001));

            // 正确 OTP 绑定成功
            mockMvc.perform(post("/api/v1/h5/member/bind-contact")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "phone", phone,
                                    "otpCode", bindOtp
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            // 同一 OTP 不可二次复用
            mockMvc.perform(post("/api/v1/h5/member/bind-contact")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + h5Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "phone", phone,
                                    "otpCode", bindOtp
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(40001));

            // 5. 匿名态找回密码 OTP 流程
            mockMvc.perform(post("/api/v1/h5/auth/send-otp")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "scene", "FORGET_PWD",
                                    "target", phone
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            String forgetOtp = extractLatestOtp(phone, "OTP_FORGET_PWD");

            // 不传 otpCode 应被拒绝
            mockMvc.perform(post("/api/v1/h5/auth/forget-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "account", account,
                                    "contact", phone,
                                    "newPassword", "Reset@8888"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(40001));

            // 传入有效 otpCode 重置成功并可用新密码登录
            mockMvc.perform(post("/api/v1/h5/auth/forget-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "account", account,
                                    "contact", phone,
                                    "newPassword", "Reset@8888",
                                    "otpCode", forgetOtp
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));

            mockMvc.perform(post("/api/v1/h5/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "account", account,
                                    "password", "Reset@8888"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));
        } finally {
            server.stop(0);
            jdbcTemplate.update(
                    "UPDATE sys_notify_channel SET endpoint_config = ? WHERE id = 1",
                    "{\"provider\":\"mock-sms\",\"sender\":\"GameNext\"}"
            );
            jdbcTemplate.update(
                    "UPDATE sys_notify_channel SET endpoint_config = ? WHERE id = 3",
                    "{\"botToken\":\"mock-token\",\"chatId\":\"@gamenext_ops\"}"
            );
        }
    }

    private String extractLatestOtp(String target, String bizType) {
        String content = jdbcTemplate.queryForObject(
                "SELECT content FROM sys_notify_log WHERE target = ? AND biz_type = ? ORDER BY id DESC LIMIT 1",
                String.class, target, bizType);
        Assertions.assertNotNull(content);
        Matcher matcher = OTP_PATTERN.matcher(content);
        Assertions.assertTrue(matcher.find(), "日志内容应包含6位数字验证码: " + content);
        return matcher.group(1);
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

    private JsonNode register(String account, String password, String nickname) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/h5/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "password", password,
                                "nickname", nickname
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return readData(res);
    }

    private JsonNode readData(MvcResult res) throws Exception {
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
    }
}
