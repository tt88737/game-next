package com.gamenext;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "game-next.auth.register-rate-limit-max=5")
class SecurityHardeningIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldExposeHealthEndpointWithoutAuth() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.status").value("UP"));
    }

    @Test
    void shouldRestrictCorsToConfiguredOrigins() throws Exception {
        mockMvc.perform(options("/api/v1/health")
                        .header(HttpHeaders.ORIGIN, "http://localhost:3335")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3335"));

        mockMvc.perform(options("/api/v1/health")
                        .header(HttpHeaders.ORIGIN, "https://evil.example.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void shouldLockH5LoginAfterFiveFailuresAndClearOnSuccess() throws Exception {
        String account = "sec_h5_lock_user";
        mockMvc.perform(post("/api/v1/h5/auth/register")
                        .header("X-Forwarded-For", "198.51.100.10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "password", "Pass123456"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 4 failures then 1 success should clear failure counter
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(post("/api/v1/h5/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "account", account,
                                    "password", "WrongPass!"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(40100));
        }

        mockMvc.perform(post("/api/v1/h5/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "password", "Pass123456"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 5 consecutive failures -> 6th attempt locked (40300)
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/h5/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "account", account,
                                    "password", "WrongPass!"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(40100));
        }

        mockMvc.perform(post("/api/v1/h5/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account,
                                "password", "Pass123456"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40300));
    }

    @Test
    void shouldEnforceRegisterIpRateLimitAndForgetPasswordLimit() throws Exception {
        String ip = "198.51.100.77";
        for (int i = 1; i <= 5; i++) {
            mockMvc.perform(post("/api/v1/h5/auth/register")
                            .header("X-Forwarded-For", ip)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "account", "ip_limit_u_" + i,
                                    "password", "Pass123456"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));
        }

        // 6th registration from same IP within 1 minute should be blocked
        mockMvc.perform(post("/api/v1/h5/auth/register")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", "ip_limit_u_6",
                                "password", "Pass123456"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40300));

        // Different IP should still be allowed
        mockMvc.perform(post("/api/v1/h5/auth/register")
                        .header("X-Forwarded-For", "198.51.100.78")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", "ip_limit_u_other",
                                "password", "Pass123456"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // Forget password 5 failures -> 6th blocked
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/h5/auth/forget-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "account", "nonexistent_fp_user",
                                    "contact", "13800138000",
                                    "newPassword", "NewPass123"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(40400));
        }

        mockMvc.perform(post("/api/v1/h5/auth/forget-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", "nonexistent_fp_user",
                                "contact", "13800138000",
                                "newPassword", "NewPass123"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50000));
    }

    @Test
    void shouldFailStartupInProdProfileWithoutRequiredSecrets() {
        Assertions.assertThrows(Exception.class, () ->
                new SpringApplicationBuilder(GameNextApplication.class)
                        .web(WebApplicationType.NONE)
                        .profiles("prod")
                        .run()
        );
    }
}
