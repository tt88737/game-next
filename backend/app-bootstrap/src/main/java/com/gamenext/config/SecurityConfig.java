package com.gamenext.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.Result;
import com.gamenext.common.security.JwtAuthenticationFilter;
import com.gamenext.security.AdminIpWhitelistFilter;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.util.StringUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final AdminIpWhitelistFilter adminIpWhitelistFilter;
    private final ObjectMapper objectMapper;

    @Value("${game-next.cors.allowed-origins:http://localhost:3335,http://localhost:5175,http://127.0.0.1:3335,http://127.0.0.1:5175}")
    private String corsAllowedOrigins;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, resp, authEx) ->
                                writeJsonError(resp, HttpServletResponse.SC_UNAUTHORIZED, ErrorCode.UNAUTHORIZED))
                        .accessDeniedHandler((req, resp, accessEx) ->
                                writeJsonError(resp, HttpServletResponse.SC_FORBIDDEN, ErrorCode.FORBIDDEN))
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/health").permitAll()
                        .requestMatchers("/api/v1/admin/auth/login", "/api/v1/admin/auth/totp/bind-and-login").permitAll()
                        .requestMatchers("/api/v1/h5/auth/register", "/api/v1/h5/auth/login", "/api/v1/h5/auth/forget-password", "/api/v1/h5/auth/send-otp").permitAll()
                        .requestMatchers("/api/v1/public/finance/notify/**", "/api/v1/callback/game/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/h5/ops/notices", "/api/v1/h5/ops/banners", "/api/v1/h5/ops/help-articles", "/api/v1/h5/ops/customer-services").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/h5/public/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/h5/public/app-download/*/track", "/api/v1/h5/public/landing/*/click").permitAll()
                        .requestMatchers("/uploads/kyc/**").denyAll()
                        .requestMatchers(HttpMethod.GET, "/uploads/**").permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/h5/**").hasRole("H5")
                        .anyRequest().authenticated()
                )
                .addFilterBefore(adminIpWhitelistFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        List<String> origins = Arrays.stream(corsAllowedOrigins.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .filter(origin -> !"*".equals(origin))
                .toList();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    private void writeJsonError(HttpServletResponse response, int status, ErrorCode errorCode) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(
                Result.fail(errorCode.getCode(), errorCode.getDefaultMessage())
        ));
    }
}
