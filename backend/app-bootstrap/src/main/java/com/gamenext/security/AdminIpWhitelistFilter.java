package com.gamenext.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.Result;
import com.gamenext.common.web.ClientIpResolver;
import com.gamenext.system.service.SysIpWhitelistService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 管理端 IP 白名单校验过滤器。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminIpWhitelistFilter extends OncePerRequestFilter {

    private final SysIpWhitelistService sysIpWhitelistService;
    private final ObjectMapper objectMapper;
    private final ClientIpResolver clientIpResolver;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }
        String uri = request.getRequestURI();
        return uri == null || !uri.startsWith("/api/v1/admin/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String clientIp = clientIpResolver.resolve(request);
        if (!sysIpWhitelistService.isAdminIpAllowed(clientIp)) {
            log.warn("管理端请求被 IP 白名单拦截: ip={}, uri={}", clientIp, request.getRequestURI());
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(objectMapper.writeValueAsString(
                    Result.fail(ErrorCode.FORBIDDEN.getCode(), "IP不在管理端白名单内")
            ));
            return;
        }
        filterChain.doFilter(request, response);
    }
}
