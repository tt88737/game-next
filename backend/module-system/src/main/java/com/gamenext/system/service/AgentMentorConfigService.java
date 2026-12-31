package com.gamenext.system.service;

import com.gamenext.common.api.SysConfigMutationApi;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.system.dto.AgentMentorConfigDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

/**
 * 代理专属导师入口配置管理（强制 URL 安全协议白名单）。
 */
@Service
@RequiredArgsConstructor
public class AgentMentorConfigService {

    private static final Set<String> ALLOWED_SCHEMES = Set.of("https", "http", "tg");
    private static final String DEFAULT_LABEL = "专属导师一对一扶持";

    private final SysConfigQueryApi sysConfigQueryApi;
    private final SysConfigMutationApi sysConfigMutationApi;

    public AgentMentorConfigDTO getConfig() {
        String enabledStr = sysConfigQueryApi.getString("agent_mentor_enabled", "0");
        boolean enabled = "1".equals(enabledStr) || "true".equalsIgnoreCase(enabledStr);
        String label = sysConfigQueryApi.getString("agent_mentor_label", DEFAULT_LABEL);
        String url = sysConfigQueryApi.getString("agent_mentor_url", "");
        return AgentMentorConfigDTO.builder()
                .enabled(enabled)
                .label(StringUtils.hasText(label) ? label.trim() : DEFAULT_LABEL)
                .url(sanitizeUrl(url))
                .build();
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentMentorConfigDTO updateConfig(AgentMentorConfigDTO req) {
        if (req == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "配置内容不能为空");
        }
        boolean enabled = Boolean.TRUE.equals(req.getEnabled());
        String label = StringUtils.hasText(req.getLabel()) ? req.getLabel().trim() : DEFAULT_LABEL;
        if (label.length() > 64) {
            throw new BizException(ErrorCode.PARAM_ERROR, "按钮文案不能超过 64 个字符");
        }
        String url = req.getUrl() == null ? "" : req.getUrl().trim();
        validateMentorUrl(url);
        if (enabled && !StringUtils.hasText(url)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "启用专属导师入口时，跳转链接不能为空");
        }

        sysConfigMutationApi.upsertValue(
                "agent_mentor_enabled", "代理专属导师入口是否启用",
                enabled ? "1" : "0", "growth", "1-启用，0-关闭");
        sysConfigMutationApi.upsertValue(
                "agent_mentor_label", "代理专属导师按钮文案",
                label, "growth", "H5 推广页导师入口展示文案");
        sysConfigMutationApi.upsertValue(
                "agent_mentor_url", "代理专属导师跳转链接",
                url, "growth", "仅允许 https:// / http:// / tg:// 白名单协议");

        return getConfig();
    }

    public static void validateMentorUrl(String url) {
        if (!StringUtils.hasText(url)) {
            return;
        }
        String trimmed = url.trim();
        if (trimmed.length() > 512) {
            throw new BizException(ErrorCode.PARAM_ERROR, "导师链接长度不能超过 512 个字符");
        }
        if (trimmed.contains(" ") || trimmed.contains("\n") || trimmed.contains("\r") || trimmed.contains("\t")) {
            throw new BizException(ErrorCode.PARAM_ERROR, "导师链接格式非法");
        }
        URI uri;
        try {
            uri = URI.create(trimmed);
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.PARAM_ERROR, "导师链接格式非法");
        }
        String scheme = uri.getScheme();
        if (!StringUtils.hasText(scheme) || !ALLOWED_SCHEMES.contains(scheme.toLowerCase(Locale.ROOT))) {
            throw new BizException(ErrorCode.PARAM_ERROR, "导师链接仅允许 https://、http:// 或 tg:// 协议");
        }
        String host = uri.getHost();
        if (!StringUtils.hasText(host)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "导师链接必须包含有效主机名");
        }
    }

    private String sanitizeUrl(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "";
        }
        try {
            validateMentorUrl(raw);
            return raw.trim();
        } catch (Exception ex) {
            return "";
        }
    }
}
