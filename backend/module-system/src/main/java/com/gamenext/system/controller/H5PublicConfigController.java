package com.gamenext.system.controller;

import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.result.Result;
import com.gamenext.system.dto.AgentMentorConfigDTO;
import com.gamenext.system.dto.ComplianceConfigDTO;
import com.gamenext.system.dto.I18nOverridesVO;
import com.gamenext.system.dto.LegalDocumentVO;
import com.gamenext.system.dto.OpsLandingPageVO;
import com.gamenext.system.dto.SiteConfigBundleVO;
import com.gamenext.system.entity.OpsAppDownload;
import com.gamenext.system.entity.OpsDomainPool;
import com.gamenext.system.entity.OpsSitePartner;
import com.gamenext.system.service.AgentMentorConfigService;
import com.gamenext.system.service.ComplianceConfigService;
import com.gamenext.system.service.LegalDocumentService;
import com.gamenext.system.service.OpsLandingPageService;
import com.gamenext.system.service.OpsPromotionHubService;
import com.gamenext.system.service.SiteConfigService;
import com.gamenext.system.service.SysAreaCodeService;
import com.gamenext.system.service.SysI18nMessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/h5/public")
@RequiredArgsConstructor
public class H5PublicConfigController {

    private final SysAreaCodeService sysAreaCodeService;
    private final SysI18nMessageService sysI18nMessageService;
    private final OpsPromotionHubService opsPromotionHubService;
    private final OpsLandingPageService opsLandingPageService;
    private final SiteConfigService siteConfigService;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final AgentMentorConfigService agentMentorConfigService;
    private final ComplianceConfigService complianceConfigService;
    private final LegalDocumentService legalDocumentService;

    @GetMapping("/config")
    public Result<PublicConfigVO> getPublicConfig() {
        SiteConfigBundleVO bundle = siteConfigService.getSiteConfigBundle();

        List<AreaCodeItem> areaCodes = sysAreaCodeService.listEnabled().stream()
                .map(a -> new AreaCodeItem(a.getId(), a.getCountryName(), a.getDialCode(), a.getLangCode()))
                .toList();

        I18nOverridesVO i18nOverrides = sysI18nMessageService.getI18nOverrides();
        Map<String, Map<String, String>> i18nBundles =
                sysI18nMessageService.getAllLocaleBundles(bundle.locale().enabledLangs());
        SiteConfigBundleVO.PublicLocaleConfig publicLocale = new SiteConfigBundleVO.PublicLocaleConfig(
                bundle.locale().defaultLang(),
                bundle.locale().enabledLangs(),
                bundle.locale().timezone()
        );

        String flbEnabledStr = sysConfigQueryApi.getString("first_recharge_loss_back_enabled", "1");
        boolean flbEnabled = "1".equals(flbEnabledStr) || "true".equalsIgnoreCase(flbEnabledStr);
        FirstLossBackPublicConfig firstLossBack = new FirstLossBackPublicConfig(
                flbEnabled,
                sysConfigQueryApi.getDecimal("first_recharge_loss_back_rate", new BigDecimal("0.10")),
                sysConfigQueryApi.getDecimal("first_recharge_loss_back_max", new BigDecimal("188.00")),
                sysConfigQueryApi.getDecimal("first_recharge_loss_back_min_recharge", new BigDecimal("100.00")),
                sysConfigQueryApi.getDecimal("first_recharge_loss_back_min_loss", new BigDecimal("50.00")),
                sysConfigQueryApi.getDecimal("first_recharge_loss_back_turnover_multiplier", BigDecimal.ONE)
        );
        AgentMentorConfigDTO agentMentor = agentMentorConfigService.getConfig();
        ComplianceConfigDTO cc = complianceConfigService.getConfig();
        CompliancePublicConfig compliance = new CompliancePublicConfig(
                cc.getRequireAgeTerms(),
                cc.getEnableCookieBanner(),
                cc.getEnableResponsibleGaming(),
                cc.getRequireKycForWithdraw()
        );

        return Result.ok(new PublicConfigVO(
                bundle.brand().siteName(),
                bundle.minWithdrawAmount(),
                bundle.safeDailyRate(),
                bundle.checkinMinRecharge(),
                bundle.lotteryFeeRate(),
                bundle.serviceUrl(),
                bundle.apkDownloadUrl(),
                bundle.withdrawFeeRate(),
                areaCodes,
                i18nOverrides,
                bundle.brand(),
                bundle.currency(),
                bundle.theme(),
                bundle.features(),
                publicLocale,
                i18nBundles,
                bundle.homeLayout(),
                firstLossBack,
                agentMentor,
                compliance
        ));
    }

    @GetMapping("/legal-docs")
    public Result<List<LegalDocumentVO>> getPublicLegalDocs(
            @RequestParam(name = "docType", required = false) String docType,
            @RequestParam(name = "locale", required = false, defaultValue = "zh-CN") String locale) {
        return Result.ok(legalDocumentService.listPublicDocuments(docType, locale));
    }

    @GetMapping(value = "/manifest.webmanifest", produces = "application/manifest+json;charset=UTF-8")
    public ResponseEntity<Map<String, Object>> getDynamicManifest() {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/manifest+json;charset=UTF-8"))
                .cacheControl(CacheControl.noStore().mustRevalidate())
                .body(siteConfigService.buildWebManifest());
    }

    // ==================== Spec 46：多域名防封池与 APK 分包免登录接口 ====================

    @GetMapping("/active-domain")
    public Result<OpsDomainPool> getActiveDomain(
            @RequestParam(name = "domainType", required = false) String domainType,
            @RequestParam(name = "channelCode", required = false) String channelCode) {
        return Result.ok(opsPromotionHubService.getActiveDomain(domainType, channelCode));
    }

    @GetMapping("/app-download")
    public Result<OpsAppDownload> getPublicAppDownload(
            @RequestParam(name = "channelCode", required = false) String channelCode,
            @RequestParam(name = "platform", required = false) String platform) {
        return Result.ok(opsPromotionHubService.getPublicAppDownload(channelCode, platform));
    }

    @PostMapping("/app-download/{id}/track")
    public Result<OpsAppDownload> trackAppDownload(@PathVariable Long id) {
        return Result.ok(opsPromotionHubService.trackAppDownload(id));
    }

    // ==================== Spec 47：落地页模板与合作伙伴免登录接口 ====================

    @GetMapping("/landing/{pageCode}")
    public Result<OpsLandingPageVO> getPublicLandingPage(@PathVariable String pageCode) {
        return Result.ok(opsLandingPageService.getPublicLandingPage(pageCode));
    }

    @PostMapping("/landing/{pageCode}/click")
    public Result<OpsLandingPageVO> trackLandingClick(@PathVariable String pageCode) {
        return Result.ok(opsLandingPageService.trackLandingClick(pageCode));
    }

    @GetMapping("/partners")
    public Result<List<OpsSitePartner>> listPublicPartners() {
        return Result.ok(opsLandingPageService.listEnabledPartners());
    }

    public record AreaCodeItem(
            Long id,
            String countryName,
            String dialCode,
            String langCode
    ) {
    }

    public record FirstLossBackPublicConfig(
            Boolean enabled,
            BigDecimal rate,
            BigDecimal maxAmount,
            BigDecimal minRecharge,
            BigDecimal minLoss,
            BigDecimal turnoverMultiplier
    ) {
    }

    public record CompliancePublicConfig(
            Boolean requireAgeTerms,
            Boolean enableCookieBanner,
            Boolean enableResponsibleGaming,
            Boolean requireKycForWithdraw
    ) {
    }

    public record PublicConfigVO(
            String siteName,
            BigDecimal minWithdrawAmount,
            BigDecimal safeDailyRate,
            BigDecimal checkinMinRecharge,
            BigDecimal lotteryFeeRate,
            String serviceUrl,
            String apkDownloadUrl,
            BigDecimal withdrawFeeRate,
            List<AreaCodeItem> areaCodes,
            I18nOverridesVO i18nOverrides,
            SiteConfigBundleVO.BrandConfig brand,
            SiteConfigBundleVO.CurrencyConfig currency,
            SiteConfigBundleVO.ThemeConfig theme,
            SiteConfigBundleVO.FeatureFlagsConfig features,
            SiteConfigBundleVO.PublicLocaleConfig locale,
            Map<String, Map<String, String>> i18nBundles,
            List<SiteConfigBundleVO.HomeSectionConfig> homeLayout,
            FirstLossBackPublicConfig firstLossBack,
            AgentMentorConfigDTO agentMentor,
            CompliancePublicConfig compliance
    ) {
    }
}
