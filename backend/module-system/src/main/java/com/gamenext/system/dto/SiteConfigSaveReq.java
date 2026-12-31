package com.gamenext.system.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 后台保存白标站点配置请求体
 */
@Data
public class SiteConfigSaveReq {

    private BrandReq brand;
    private CurrencyReq currency;
    private ThemeReq theme;
    private FeatureFlagsReq features;
    private LocaleReq locale;
    private StorageReq storage;
    private List<HomeSectionReq> homeLayout;

    private String serviceUrl;
    private String apkDownloadUrl;
    private BigDecimal minWithdrawAmount;
    private BigDecimal withdrawFeeRate;
    private BigDecimal safeDailyRate;
    private BigDecimal checkinMinRecharge;
    private BigDecimal lotteryFeeRate;

    @Data
    public static class BrandReq {
        private String siteName;
        private String brandTagline;
        private String siteLogoUrl;
        private String siteFaviconUrl;
        private String copyright;
        private String pwaAppName;
        private String pwaShortName;
        private String pwaThemeColor;
        private String pwaBgColor;
        private String pwaIcon192Url;
        private String pwaIcon512Url;
    }

    @Data
    public static class CurrencyReq {
        private String code;
        private String symbol;
        private Integer decimals;
        private String position;
        private List<BigDecimal> quickRechargeAmounts;
        private List<BigDecimal> quickBetAmounts;
        private BigDecimal usdtExchangeRate;
    }

    @Data
    public static class ThemeReq {
        private String preset;
        private ThemeTokensReq tokens;
    }

    @Data
    public static class ThemeTokensReq {
        private String primaryColor;
        private String accentColor;
        private Integer cardRadius;
    }

    @Data
    public static class FeatureFlagsReq {
        private Boolean enableLottery;
        private Boolean enableThirdGames;
        private Boolean enableSafe;
        private Boolean enableMall;
        private Boolean enableChampionship;
        private Boolean enableAgentApply;
        private Boolean enablePwaBanner;
        private Boolean enableLiveChat;
        private String registerMode;
        private Boolean requireInviteCode;
        private List<String> enabledWithdrawTypes;
    }

    @Data
    public static class LocaleReq {
        private String defaultLang;
        private List<String> enabledLangs;
        private String timezone;
        private String h5BaseUrl;
    }

    @Data
    public static class StorageReq {
        private String provider;
        private String s3Endpoint;
        private String s3Bucket;
        private String s3Region;
        private String s3AccessKey;
        private String s3SecretKey;
        private String cdnBaseUrl;
    }

    @Data
    public static class HomeSectionReq {
        private String key;
        private String title;
        private Boolean visible;
        private Integer sortOrder;
    }
}
