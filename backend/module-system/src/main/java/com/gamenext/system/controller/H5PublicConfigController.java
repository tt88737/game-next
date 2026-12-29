package com.gamenext.system.controller;

import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.result.Result;
import com.gamenext.system.dto.I18nOverridesVO;
import com.gamenext.system.dto.OpsLandingPageVO;
import com.gamenext.system.entity.OpsAppDownload;
import com.gamenext.system.entity.OpsDomainPool;
import com.gamenext.system.entity.OpsSitePartner;
import com.gamenext.system.service.OpsLandingPageService;
import com.gamenext.system.service.OpsPromotionHubService;
import com.gamenext.system.service.SysAreaCodeService;
import com.gamenext.system.service.SysI18nMessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/h5/public")
@RequiredArgsConstructor
public class H5PublicConfigController {

    private static final BigDecimal DEFAULT_MIN_WITHDRAW = new BigDecimal("100");
    private static final BigDecimal DEFAULT_SAFE_DAILY_RATE = new BigDecimal("0.001");
    private static final BigDecimal DEFAULT_CHECKIN_MIN_RECHARGE = new BigDecimal("100");
    private static final BigDecimal DEFAULT_LOTTERY_FEE_RATE = new BigDecimal("0.02");
    private static final BigDecimal MAX_LOTTERY_FEE_RATE = new BigDecimal("0.5");

    private final SysConfigQueryApi sysConfigQueryApi;
    private final SysAreaCodeService sysAreaCodeService;
    private final SysI18nMessageService sysI18nMessageService;
    private final OpsPromotionHubService opsPromotionHubService;
    private final OpsLandingPageService opsLandingPageService;

    @GetMapping("/config")
    public Result<PublicConfigVO> getPublicConfig() {
        String siteName = sysConfigQueryApi.getString("site_name", "Game Next");

        BigDecimal minWithdrawAmount = sysConfigQueryApi.getDecimal("min_withdraw_amount", DEFAULT_MIN_WITHDRAW);
        if (minWithdrawAmount == null || minWithdrawAmount.compareTo(BigDecimal.ZERO) < 0) {
            minWithdrawAmount = DEFAULT_MIN_WITHDRAW;
        }

        BigDecimal safeDailyRate = sysConfigQueryApi.getDecimal("safe_daily_rate", DEFAULT_SAFE_DAILY_RATE);
        if (safeDailyRate == null || safeDailyRate.compareTo(BigDecimal.ZERO) <= 0) {
            safeDailyRate = DEFAULT_SAFE_DAILY_RATE;
        }

        BigDecimal checkinMinRecharge = sysConfigQueryApi.getDecimal("checkin_min_recharge", DEFAULT_CHECKIN_MIN_RECHARGE);
        if (checkinMinRecharge == null || checkinMinRecharge.compareTo(BigDecimal.ZERO) < 0) {
            checkinMinRecharge = DEFAULT_CHECKIN_MIN_RECHARGE;
        }

        BigDecimal lotteryFeeRate = sysConfigQueryApi.getDecimal("lottery_fee_rate", DEFAULT_LOTTERY_FEE_RATE);
        if (lotteryFeeRate == null
                || lotteryFeeRate.compareTo(BigDecimal.ZERO) < 0
                || lotteryFeeRate.compareTo(MAX_LOTTERY_FEE_RATE) >= 0) {
            lotteryFeeRate = DEFAULT_LOTTERY_FEE_RATE;
        }

        String serviceUrl = sysConfigQueryApi.getString("service_url", "https://t.me/gamenext_support");
        String apkDownloadUrl = sysConfigQueryApi.getString("apk_download_url", "/download/game-next.apk");

        BigDecimal withdrawFeeRate = sysConfigQueryApi.getDecimal("withdraw_fee_rate", BigDecimal.ZERO);
        if (withdrawFeeRate == null
                || withdrawFeeRate.compareTo(BigDecimal.ZERO) < 0
                || withdrawFeeRate.compareTo(MAX_LOTTERY_FEE_RATE) >= 0) {
            withdrawFeeRate = BigDecimal.ZERO;
        }

        List<AreaCodeItem> areaCodes = sysAreaCodeService.listEnabled().stream()
                .map(a -> new AreaCodeItem(a.getId(), a.getCountryName(), a.getDialCode(), a.getLangCode()))
                .toList();

        I18nOverridesVO i18nOverrides = sysI18nMessageService.getI18nOverrides();

        return Result.ok(new PublicConfigVO(
                siteName,
                minWithdrawAmount,
                safeDailyRate,
                checkinMinRecharge,
                lotteryFeeRate,
                serviceUrl,
                apkDownloadUrl,
                withdrawFeeRate,
                areaCodes,
                i18nOverrides
        ));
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
            I18nOverridesVO i18nOverrides
    ) {
    }
}
