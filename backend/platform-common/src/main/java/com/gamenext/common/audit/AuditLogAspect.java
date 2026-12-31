package com.gamenext.common.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gamenext.common.result.Result;
import com.gamenext.common.security.LoginUser;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.validation.BindingResult;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.HandlerMapping;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 操作审计日志 AOP 切面。
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class AuditLogAspect {

    private static final int MAX_PARAMS_LENGTH = 2000;
    private static final int MAX_ERROR_MSG_LENGTH = 500;
    private static final int MAX_TARGET_ID_LENGTH = 128;
    private static final int MAX_IP_LENGTH = 64;
    private static final int MAX_URI_LENGTH = 255;

    private static final Pattern SENSITIVE_JSON_PATTERN = Pattern.compile(
            "\"([^\"]*(?:password|newpassword|oldpassword|secret|token)[^\"]*)\"\\s*:\\s*\"[^\"]*\"",
            Pattern.CASE_INSENSITIVE
    );

    private final ObjectProvider<AuditLogWriterApi> auditLogWriterApiProvider;
    private final ObjectMapper objectMapper;

    @Around("@annotation(auditLog)")
    public Object around(ProceedingJoinPoint joinPoint, AuditLog auditLog) throws Throwable {
        long startTime = System.currentTimeMillis();
        HttpServletRequest request = getCurrentRequest();

        String requestMethod = request != null ? truncate(request.getMethod(), 10) : "";
        String requestUri = request != null ? truncate(request.getRequestURI(), MAX_URI_LENGTH) : "";
        String clientIp = request != null ? truncate(resolveClientIp(request), MAX_IP_LENGTH) : "";
        String targetId = request != null ? truncate(resolveTargetId(request), MAX_TARGET_ID_LENGTH) : "";

        List<Object> filteredArgs = filterSerializableArgs(joinPoint.getArgs());
        String requestParams = buildSanitizedParams(filteredArgs);
        String usernameFromArgs = extractUsernameFromArgs(filteredArgs);

        Integer status = 1;
        String errorMsg = "";
        Object result = null;

        try {
            result = joinPoint.proceed();
            return result;
        } catch (Throwable ex) {
            status = 0;
            String rawMsg = ex.getMessage();
            if (!StringUtils.hasText(rawMsg)) {
                rawMsg = ex.getClass().getSimpleName();
            }
            errorMsg = truncate(rawMsg, MAX_ERROR_MSG_LENGTH);
            throw ex;
        } finally {
            long costMs = System.currentTimeMillis() - startTime;
            AuditSnapshotContext.SnapshotHolder snapshot = AuditSnapshotContext.consume();
            Long savedId = saveAuditLogSafely(auditLog, requestMethod, requestUri, requestParams,
                    clientIp, targetId, usernameFromArgs, status, errorMsg, costMs, snapshot);
            if (savedId != null && result instanceof Result<?> res
                    && res.getData() instanceof AuditRollbackIdReceiver receiver) {
                receiver.setNewAuditLogId(savedId);
            }
        }
    }

    private Long saveAuditLogSafely(AuditLog auditLog,
                                    String requestMethod,
                                    String requestUri,
                                    String requestParams,
                                    String clientIp,
                                    String targetId,
                                    String usernameFromArgs,
                                    Integer status,
                                    String errorMsg,
                                    long costMs,
                                    AuditSnapshotContext.SnapshotHolder snapshot) {
        try {
            AuditLogWriterApi writer = auditLogWriterApiProvider.getIfAvailable();
            if (writer == null) {
                return null;
            }
            AuditLogRecord record = new AuditLogRecord();
            LoginUser currentUser = getLoginUserOrNull();
            if (currentUser != null) {
                record.setOperatorId(currentUser.getUserId());
                record.setOperatorName(truncate(currentUser.getAccount(), 64));
            } else {
                record.setOperatorId(null);
                record.setOperatorName(truncate(usernameFromArgs, 64));
            }
            record.setModule(truncate(auditLog.module(), 50));
            record.setAction(truncate(auditLog.action(), 100));
            if (snapshot != null) {
                record.setTargetType(truncate(snapshot.targetType(), 64));
                String effectiveTargetId = StringUtils.hasText(snapshot.targetId()) ? snapshot.targetId() : targetId;
                record.setTargetId(truncate(effectiveTargetId, MAX_TARGET_ID_LENGTH));
                record.setBeforeJson(snapshot.beforeJson());
                record.setAfterJson(snapshot.afterJson());
                record.setRollbackOfId(snapshot.rollbackOfId());
            } else {
                record.setTargetId(targetId);
            }
            record.setRequestMethod(requestMethod);
            record.setRequestUri(requestUri);
            record.setRequestParams(requestParams);
            record.setClientIp(clientIp);
            record.setStatus(status);
            record.setErrorMsg(errorMsg);
            record.setCostMs(costMs);

            return writer.writeAndReturnId(record);
        } catch (Throwable ex) {
            log.warn("写入操作审计日志失败，已忽略以保障主业务: {}", ex.getMessage());
            return null;
        }
    }

    private HttpServletRequest getCurrentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            return attrs.getRequest();
        }
        return null;
    }

    private LoginUser getLoginUserOrNull() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof LoginUser loginUser) {
            return loginUser;
        }
        return null;
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(forwarded)) {
            for (String part : forwarded.split(",")) {
                String candidate = part.trim();
                if (StringUtils.hasText(candidate) && !"unknown".equalsIgnoreCase(candidate)) {
                    return candidate;
                }
            }
        }
        String realIp = request.getHeader("X-Real-IP");
        if (StringUtils.hasText(realIp) && !"unknown".equalsIgnoreCase(realIp.trim())) {
            return realIp.trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "";
    }

    private String resolveTargetId(HttpServletRequest request) {
        Object attr = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (attr instanceof Map<?, ?> pathVars && !pathVars.isEmpty()) {
            Object id = pathVars.get("id");
            if (id != null) {
                return String.valueOf(id);
            }
            for (Object val : pathVars.values()) {
                if (val != null) {
                    return String.valueOf(val);
                }
            }
        }
        return "";
    }

    private List<Object> filterSerializableArgs(Object[] args) {
        List<Object> result = new ArrayList<>();
        if (args == null) {
            return result;
        }
        for (Object arg : args) {
            if (arg == null
                    || arg instanceof ServletRequest
                    || arg instanceof ServletResponse
                    || arg instanceof BindingResult
                    || arg instanceof MultipartFile
                    || arg instanceof MultipartFile[]) {
                continue;
            }
            result.add(arg);
        }
        return result;
    }

    private String extractUsernameFromArgs(List<Object> args) {
        for (Object arg : args) {
            try {
                JsonNode node = objectMapper.valueToTree(arg);
                if (node != null && node.isObject() && node.has("username")) {
                    String username = node.get("username").asText("");
                    if (StringUtils.hasText(username)) {
                        return username.trim();
                    }
                }
            } catch (Exception ignored) {
                // 忽略非 POJO 参数
            }
        }
        return "";
    }

    private String buildSanitizedParams(List<Object> args) {
        if (args.isEmpty()) {
            return "";
        }
        try {
            Object target = args.size() == 1 ? args.get(0) : args;
            JsonNode tree = objectMapper.valueToTree(target);
            sanitizeJsonNode(tree);
            String json = objectMapper.writeValueAsString(tree);
            json = SENSITIVE_JSON_PATTERN.matcher(json).replaceAll("\"$1\":\"***\"");
            return truncate(json, MAX_PARAMS_LENGTH);
        } catch (Exception ex) {
            String fallback = SENSITIVE_JSON_PATTERN.matcher(String.valueOf(args))
                    .replaceAll("\"$1\":\"***\"");
            return truncate(fallback, MAX_PARAMS_LENGTH);
        }
    }

    private void sanitizeJsonNode(JsonNode node) {
        if (node == null) {
            return;
        }
        if (node instanceof ObjectNode objectNode) {
            Iterator<String> fieldNames = objectNode.fieldNames();
            List<String> keys = new ArrayList<>();
            fieldNames.forEachRemaining(keys::add);
            for (String key : keys) {
                if (isSensitiveKey(key)) {
                    objectNode.put(key, "***");
                } else {
                    sanitizeJsonNode(objectNode.get(key));
                }
            }
        } else if (node instanceof ArrayNode arrayNode) {
            for (JsonNode child : arrayNode) {
                sanitizeJsonNode(child);
            }
        }
    }

    private boolean isSensitiveKey(String key) {
        return AuditSnapshotSanitizer.isSensitiveKey(key);
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
