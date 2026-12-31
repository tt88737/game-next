package com.gamenext.system.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 站点白标配置聚合视图（管理端读写 & C端公开下发共用子结构）
 * 注意：StorageConfig 仅允许管理端接口返回且必须脱敏，严禁下发至 C 端公开接口。
 */
public record SiteConfigBundleVO(
        BrandConfig brand,
        CurrencyConfig currency,
        ThemeConfig theme,
        FeatureFlagsConfig features,
        LocaleConfig locale,
        StorageConfig storage,
        List<HomeSectionConfig> homeLayout,
        String serviceUrl,
        String apkDownloadUrl,
        BigDecimal minWithdrawAmount,
        BigDecimal withdrawFeeRate,
        BigDecimal safeDailyRate,
        BigDecimal checkinMinRecharge,
        BigDecimal lotteryFeeRate
) {
    public record BrandConfig(
            String siteName,
            String brandTagline,
            String siteLogoUrl,
            String siteFaviconUrl,
            String copyright,
            String pwaAppName,
            String pwaShortName,
            String pwaThemeColor,
            String pwaBgColor,
            String pwaIcon192Url,
            String pwaIcon512Url
    ) {
    }

    public record CurrencyConfig(
            String code,
            String symbol,
            Integer decimals,
            String position,
            List<BigDecimal> quickRechargeAmounts,
            List<BigDecimal> quickBetAmounts,
            BigDecimal usdtExchangeRate,
            String usdtRateUpdatedAt
    ) {
    }

    public record ThemeConfig(
            String preset,
            ThemeTokens tokens
    ) {
    }

    public record ThemeTokens(
            String primaryColor,
            String accentColor,
            Integer cardRadius
    ) {
    }

    public record FeatureFlagsConfig(
            boolean enableLottery,
            boolean enableThirdGames,
            boolean enableSafe,
            boolean enableMall,
            boolean enableChampionship,
            boolean enableAgentApply,
            boolean enablePwaBanner,
            boolean enableLiveChat,
            String registerMode,
            boolean requireInviteCode,
            List<String> enabledWithdrawTypes
    ) {
    }

    public record LocaleConfig(
            String defaultLang,
            List<String> enabledLangs,
            String timezone,
            String h5BaseUrl
    ) {
    }

    public record PublicLocaleConfig(
            String defaultLang,
            List<String> enabledLangs,
            String timezone
    ) {
    }

    public record StorageConfig(
            String provider,
            String s3Endpoint,
            String s3Bucket,
            String s3Region,
            String s3AccessKey,
            String s3SecretKeyMasked,
            boolean hasSecretKey,
            String cdnBaseUrl
    ) {
    }

    public record HomeSectionConfig(
            String key,
            String title,
            boolean visible,
            int sortOrder
    ) {
    }
}
