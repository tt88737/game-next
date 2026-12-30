package com.gamenext.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.Result;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.UrlPathHelper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 服务端白标功能开关拦截器：路径规范化防绕过 + 短 TTL 快照保护，确保关闭模块在 API 层返回 403
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SiteFeatureGuardInterceptor implements HandlerInterceptor {

    private static final long CACHE_TTL_MS = 500L;
    private static final UrlPathHelper URL_PATH_HELPER = new UrlPathHelper();

    private final SysConfigQueryApi sysConfigQueryApi;
    private final ObjectMapper objectMapper;

    private final AtomicReference<CachedFlags> cacheRef = new AtomicReference<>();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        String normalizedPath = normalizePath(request);
        String flagKey = resolveRequiredFlag(normalizedPath);
        if (flagKey == null) {
            return true;
        }
        Map<String, Object> flags = loadFlags();
        if (flags == null || !isEnabled(flags, flagKey)) {
            writeForbidden(response);
            return false;
        }
        return true;
    }

    public String normalizePath(HttpServletRequest request) {
        String path = URL_PATH_HELPER.getPathWithinApplication(request);
        if (!StringUtils.hasText(path)) {
            path = request.getRequestURI();
        }
        if (!StringUtils.hasText(path)) {
            return "";
        }
        // 去掉矩阵参数、折叠多余斜杠、处理 /./ 规范化
        String stripped = path.replaceAll(";[^/]*", "").replaceAll("/+", "/").replace("/./", "/");
        if (stripped.length() > 1 && stripped.endsWith("/")) {
            stripped = stripped.substring(0, stripped.length() - 1);
        }
        return stripped;
    }

    public String resolveRequiredFlag(String path) {
        if (!StringUtils.hasText(path)) {
            return null;
        }
        if (matchesPrefix(path, "/api/v1/h5/safe")) {
            return "enableSafe";
        }
        if (matchesPrefix(path, "/api/v1/h5/mall")) {
            return "enableMall";
        }
        if (matchesPrefix(path, "/api/v1/h5/game/lottery")) {
            return "enableLottery";
        }
        if (matchesPrefix(path, "/api/v1/h5/game/third")) {
            return "enableThirdGames";
        }
        if (matchesPrefix(path, "/api/v1/h5/activity/championship")) {
            return "enableChampionship";
        }
        return null;
    }

    private boolean matchesPrefix(String path, String prefix) {
        return path.equals(prefix) || path.startsWith(prefix + "/");
    }

    private Map<String, Object> loadFlags() {
        long now = System.currentTimeMillis();
        CachedFlags cached = cacheRef.get();
        if (cached != null && now - cached.loadedAtMs() < CACHE_TTL_MS) {
            return cached.flags();
        }
        String raw = sysConfigQueryApi.getString("site_feature_flags_json", null);
        if (!StringUtils.hasText(raw)) {
            Map<String, Object> empty = Map.of();
            cacheRef.set(new CachedFlags(now, empty));
            return empty;
        }
        try {
            Map<String, Object> parsed = objectMapper.readValue(raw, new TypeReference<>() {});
            cacheRef.set(new CachedFlags(now, parsed));
            return parsed;
        } catch (Exception ex) {
            log.error("解析 site_feature_flags_json 失败，保留上次有效快照（无快照时 Fail-Closed）: {}", ex.getMessage());
            if (cached != null) {
                cacheRef.set(new CachedFlags(now, cached.flags()));
                return cached.flags();
            }
            return null;
        }
    }

    private boolean isEnabled(Map<String, Object> flags, String key) {
        Object val = flags.get(key);
        if (val == null) {
            return true;
        }
        if (val instanceof Boolean b) {
            return b;
        }
        return !"false".equalsIgnoreCase(String.valueOf(val).trim());
    }

    private void writeForbidden(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(
                Result.fail(ErrorCode.FORBIDDEN.getCode(), "当前站点未开启该功能模块")
        ));
    }

    private record CachedFlags(long loadedAtMs, Map<String, Object> flags) {
    }
}
