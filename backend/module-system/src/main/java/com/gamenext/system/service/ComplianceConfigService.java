package com.gamenext.system.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.SysConfigMutationApi;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.audit.AuditSnapshotContext;
import com.gamenext.common.audit.AuditSnapshotSanitizer;
import com.gamenext.system.dto.ComplianceConfigDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ComplianceConfigService {

    public static final String KEY_ADMIN_REQUIRE_2FA_HIGH_RISK = "admin_require_2fa_high_risk";
    public static final String KEY_REQUIRE_AGE_TERMS = "compliance_require_age_terms";
    public static final String KEY_ENABLE_COOKIE_BANNER = "compliance_enable_cookie_banner";
    public static final String KEY_ENABLE_RESPONSIBLE_GAMING = "compliance_enable_responsible_gaming";
    public static final String KEY_REQUIRE_KYC_FOR_WITHDRAW = "compliance_require_kyc_for_withdraw";

    private final SysConfigQueryApi sysConfigQueryApi;
    private final SysConfigMutationApi sysConfigMutationApi;
    private final ObjectMapper objectMapper;

    public ComplianceConfigDTO getConfig() {
        return ComplianceConfigDTO.builder()
                .adminRequire2faHighRisk(isTrue(KEY_ADMIN_REQUIRE_2FA_HIGH_RISK, false))
                .requireAgeTerms(isTrue(KEY_REQUIRE_AGE_TERMS, false))
                .enableCookieBanner(isTrue(KEY_ENABLE_COOKIE_BANNER, true))
                .enableResponsibleGaming(isTrue(KEY_ENABLE_RESPONSIBLE_GAMING, true))
                .requireKycForWithdraw(isTrue(KEY_REQUIRE_KYC_FOR_WITHDRAW, false))
                .build();
    }

    @Transactional(rollbackFor = Exception.class)
    public ComplianceConfigDTO updateConfig(ComplianceConfigDTO req) {
        ComplianceConfigDTO before = getConfig();
        if (req != null) {
            if (req.getAdminRequire2faHighRisk() != null) {
                sysConfigMutationApi.upsertValue(KEY_ADMIN_REQUIRE_2FA_HIGH_RISK,
                        "高危配置回滚强制校验管理员2FA",
                        req.getAdminRequire2faHighRisk() ? "1" : "0",
                        "security", "1-启用，0-关闭");
            }
            if (req.getRequireAgeTerms() != null) {
                sysConfigMutationApi.upsertValue(KEY_REQUIRE_AGE_TERMS,
                        "注册强制确认年满18岁及同意协议",
                        req.getRequireAgeTerms() ? "1" : "0",
                        "compliance", "1-启用，0-关闭");
            }
            if (req.getEnableCookieBanner() != null) {
                sysConfigMutationApi.upsertValue(KEY_ENABLE_COOKIE_BANNER,
                        "H5显示Cookie隐私同意条",
                        req.getEnableCookieBanner() ? "1" : "0",
                        "compliance", "1-启用，0-关闭");
            }
            if (req.getEnableResponsibleGaming() != null) {
                sysConfigMutationApi.upsertValue(KEY_ENABLE_RESPONSIBLE_GAMING,
                        "启用负责任博彩自助限额与强拦截",
                        req.getEnableResponsibleGaming() ? "1" : "0",
                        "compliance", "1-启用，0-关闭");
            }
            if (req.getRequireKycForWithdraw() != null) {
                sysConfigMutationApi.upsertValue(KEY_REQUIRE_KYC_FOR_WITHDRAW,
                        "提现强制要求KYC实名通过",
                        req.getRequireKycForWithdraw() ? "1" : "0",
                        "compliance", "1-启用，0-关闭");
            }
        }
        ComplianceConfigDTO after = getConfig();
        AuditSnapshotContext.record(
                "COMPLIANCE_CONFIG",
                "GLOBAL",
                AuditSnapshotSanitizer.sanitizeToJson(objectMapper, before),
                AuditSnapshotSanitizer.sanitizeToJson(objectMapper, after)
        );
        return after;
    }

    private boolean isTrue(String key, boolean fallback) {
        String raw = sysConfigQueryApi.getString(key, fallback ? "1" : "0");
        return "1".equals(raw) || "true".equalsIgnoreCase(raw);
    }
}
