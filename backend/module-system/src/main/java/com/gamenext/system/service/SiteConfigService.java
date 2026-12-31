package com.gamenext.system.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.SysConfigMutationApi;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.audit.AuditSnapshotContext;
import com.gamenext.common.audit.AuditSnapshotSanitizer;
import com.gamenext.common.audit.ConfigRollbackHandler;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.security.PublicUrlGuard;
import com.gamenext.system.dto.SiteConfigBundleVO;
import com.gamenext.system.dto.SiteConfigBundleVO.BrandConfig;
import com.gamenext.system.dto.SiteConfigBundleVO.CurrencyConfig;
import com.gamenext.system.dto.SiteConfigBundleVO.FeatureFlagsConfig;
import com.gamenext.system.dto.SiteConfigBundleVO.HomeSectionConfig;
import com.gamenext.system.dto.SiteConfigBundleVO.LocaleConfig;
import com.gamenext.system.dto.SiteConfigBundleVO.StorageConfig;
import com.gamenext.system.dto.SiteConfigBundleVO.ThemeConfig;
import com.gamenext.system.dto.SiteConfigBundleVO.ThemeTokens;
import com.gamenext.system.dto.SiteConfigSaveReq;
import com.gamenext.system.dto.SiteSetupChecklistVO;
import com.gamenext.system.dto.SiteSetupChecklistVO.ChecklistItem;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.URI;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class SiteConfigService implements ConfigRollbackHandler {

    public static final Set<String> ALLOWED_THEME_PRESETS = Set.of(
            "black-gold", "emerald-light", "royal-blue", "crimson-vip"
    );
    public static final Set<String> ALLOWED_CURRENCY_POSITIONS = Set.of("PREFIX", "SUFFIX");
    public static final Set<String> ALLOWED_REGISTER_MODES = Set.of(
            "ALL", "PHONE_ONLY", "EMAIL_ONLY", "USERNAME_ONLY"
    );
    public static final Set<String> ALLOWED_WITHDRAW_TYPES = Set.of(
            "BANK_CARD", "UPI", "PIX", "GCASH", "PAYMAYA", "USDT_TRC20"
    );
    public static final Set<String> ALLOWED_LOCALES = Set.of(
            "zh-CN", "en-US", "pt-BR", "vi-VN", "hi-IN"
    );
    public static final Set<String> ALLOWED_STORAGE_PROVIDERS = Set.of("LOCAL", "S3");
    private static final List<HomeSectionConfig> DEFAULT_HOME_LAYOUT = List.of(
            new HomeSectionConfig("banner", "轮播图", true, 1),
            new HomeSectionConfig("notice", "跑马灯公告", true, 2),
            new HomeSectionConfig("jackpot", "实时累计奖池", true, 3),
            new HomeSectionConfig("wallet", "资产余额卡", true, 4),
            new HomeSectionConfig("quickGrid", "首充特惠与快捷入口", true, 5),
            new HomeSectionConfig("lottery", "自研极速彩票", true, 6),
            new HomeSectionConfig("thirdGames", "三方热门游戏", true, 7),
            new HomeSectionConfig("partners", "合作品牌徽标", true, 8)
    );
    private static final Map<String, String> HOME_SECTION_TITLES = DEFAULT_HOME_LAYOUT.stream()
            .collect(Collectors.toMap(HomeSectionConfig::key, HomeSectionConfig::title));

    private static final Pattern HEX_COLOR_PATTERN = Pattern.compile("^#[0-9a-fA-F]{6}$");
    private static final BigDecimal DEFAULT_MIN_WITHDRAW = new BigDecimal("100");
    private static final BigDecimal DEFAULT_SAFE_DAILY_RATE = new BigDecimal("0.001");
    private static final BigDecimal DEFAULT_CHECKIN_MIN_RECHARGE = new BigDecimal("100");
    private static final BigDecimal DEFAULT_LOTTERY_FEE_RATE = new BigDecimal("0.02");
    private static final BigDecimal MAX_RATE = new BigDecimal("0.5");
    private static final BigDecimal DEFAULT_USDT_EXCHANGE_RATE = new BigDecimal("7.25");
    private static final BigDecimal MIN_USDT_EXCHANGE_RATE = new BigDecimal("0.0001");
    private static final BigDecimal MAX_USDT_EXCHANGE_RATE = new BigDecimal("1000000");

    private static final List<BigDecimal> DEFAULT_QUICK_RECHARGE = List.of(
            new BigDecimal("100"),
            new BigDecimal("500"),
            new BigDecimal("1000"),
            new BigDecimal("5000"),
            new BigDecimal("10000")
    );
    private static final List<BigDecimal> DEFAULT_QUICK_BET = List.of(
            new BigDecimal("1"),
            new BigDecimal("10"),
            new BigDecimal("100"),
            new BigDecimal("1000")
    );
    private static final List<String> DEFAULT_WITHDRAW_TYPES = List.of(
            "BANK_CARD", "UPI", "PIX", "GCASH", "PAYMAYA", "USDT_TRC20"
    );

    private final SysConfigQueryApi sysConfigQueryApi;
    private final SysConfigMutationApi sysConfigMutationApi;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbcTemplate;

    public SiteConfigBundleVO getSiteConfigBundle() {
        String siteName = sysConfigQueryApi.getString("site_name", "Game Next");
        BrandConfig brand = new BrandConfig(
                siteName,
                sysConfigQueryApi.getString("site_brand_tagline", "尊享娱乐平台"),
                sysConfigQueryApi.getString("site_logo_url", ""),
                sysConfigQueryApi.getString("site_favicon_url", "/icons/icon-192.png"),
                sysConfigQueryApi.getString("site_copyright", "© 2026 " + siteName + ". All Rights Reserved."),
                sysConfigQueryApi.getString("pwa_app_name", siteName),
                sysConfigQueryApi.getString("pwa_short_name", compactShortName(siteName)),
                normalizeHexOrDefault(sysConfigQueryApi.getString("pwa_theme_color", "#08090c"), "#08090c"),
                normalizeHexOrDefault(sysConfigQueryApi.getString("pwa_bg_color", "#08090c"), "#08090c"),
                sysConfigQueryApi.getString("pwa_icon_192_url", "/icons/icon-192.png"),
                sysConfigQueryApi.getString("pwa_icon_512_url", "/icons/icon-512.png")
        );

        String currencyCode = sysConfigQueryApi.getString("site_currency_code", "CNY").toUpperCase(Locale.ROOT);
        String currencySymbol = sysConfigQueryApi.getString("site_currency_symbol", "¥");
        int decimals = parseIntBounded(sysConfigQueryApi.getString("site_currency_decimals", "2"), 2, 0, 2);
        String position = sysConfigQueryApi.getString("site_currency_position", "PREFIX").toUpperCase(Locale.ROOT);
        if (!ALLOWED_CURRENCY_POSITIONS.contains(position)) {
            position = "PREFIX";
        }
        List<BigDecimal> quickRecharge = parseDecimalList(
                sysConfigQueryApi.getString("site_quick_recharge_amounts", null),
                DEFAULT_QUICK_RECHARGE
        );
        List<BigDecimal> quickBet = parseDecimalList(
                sysConfigQueryApi.getString("site_quick_bet_amounts", null),
                DEFAULT_QUICK_BET
        );
        BigDecimal usdtExchangeRate = sysConfigQueryApi.getDecimal("site_usdt_exchange_rate", DEFAULT_USDT_EXCHANGE_RATE);
        if (usdtExchangeRate == null
                || usdtExchangeRate.compareTo(MIN_USDT_EXCHANGE_RATE) < 0
                || usdtExchangeRate.compareTo(MAX_USDT_EXCHANGE_RATE) > 0) {
            usdtExchangeRate = DEFAULT_USDT_EXCHANGE_RATE;
        }
        String usdtRateUpdatedAt = sysConfigQueryApi.getString("site_usdt_rate_updated_at", "");
        CurrencyConfig currency = new CurrencyConfig(
                currencyCode, currencySymbol, decimals, position, quickRecharge, quickBet,
                usdtExchangeRate, usdtRateUpdatedAt == null ? "" : usdtRateUpdatedAt.trim()
        );

        String preset = sysConfigQueryApi.getString("site_theme_preset", "black-gold").toLowerCase(Locale.ROOT);
        if (!ALLOWED_THEME_PRESETS.contains(preset)) {
            preset = "black-gold";
        }
        ThemeTokens tokens = parseThemeTokens(sysConfigQueryApi.getString("site_theme_tokens_json", "{}"));
        ThemeConfig theme = new ThemeConfig(preset, tokens);

        FeatureFlagsConfig features = parseFeatureFlags(
                sysConfigQueryApi.getString("site_feature_flags_json", "{}")
        );

        BigDecimal minWithdrawAmount = nonNegativeOrDefault(
                sysConfigQueryApi.getDecimal("min_withdraw_amount", DEFAULT_MIN_WITHDRAW),
                DEFAULT_MIN_WITHDRAW
        );
        BigDecimal withdrawFeeRate = rateOrDefault(
                sysConfigQueryApi.getDecimal("withdraw_fee_rate", BigDecimal.ZERO),
                BigDecimal.ZERO
        );
        BigDecimal safeDailyRate = positiveOrDefault(
                sysConfigQueryApi.getDecimal("safe_daily_rate", DEFAULT_SAFE_DAILY_RATE),
                DEFAULT_SAFE_DAILY_RATE
        );
        BigDecimal checkinMinRecharge = nonNegativeOrDefault(
                sysConfigQueryApi.getDecimal("checkin_min_recharge", DEFAULT_CHECKIN_MIN_RECHARGE),
                DEFAULT_CHECKIN_MIN_RECHARGE
        );
        BigDecimal lotteryFeeRate = rateOrDefault(
                sysConfigQueryApi.getDecimal("lottery_fee_rate", DEFAULT_LOTTERY_FEE_RATE),
                DEFAULT_LOTTERY_FEE_RATE
        );

        String serviceUrl = sysConfigQueryApi.getString("service_url", "https://t.me/gamenext_support");
        String apkDownloadUrl = sysConfigQueryApi.getString("apk_download_url", "/download/game-next.apk");

        LocaleConfig locale = readLocaleConfig();
        StorageConfig storage = readStorageConfigMasked();
        List<HomeSectionConfig> homeLayout = readHomeLayout();

        return new SiteConfigBundleVO(
                brand, currency, theme, features,
                locale, storage, homeLayout,
                serviceUrl, apkDownloadUrl,
                minWithdrawAmount, withdrawFeeRate, safeDailyRate, checkinMinRecharge, lotteryFeeRate
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public SiteConfigBundleVO saveSiteConfigBundle(SiteConfigSaveReq req) {
        if (req == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "配置请求体不能为空");
        }
        String beforeJson = captureSnapshot("GLOBAL");
        SiteConfigBundleVO result = applySiteConfigBundle(req);
        String afterJson = AuditSnapshotSanitizer.sanitizeToJson(objectMapper, result);
        AuditSnapshotContext.record("SITE_CONFIG", "GLOBAL", beforeJson, afterJson);
        return result;
    }

    private SiteConfigBundleVO applySiteConfigBundle(SiteConfigSaveReq req) {

        if (req.getBrand() != null) {
            saveBrandConfig(req.getBrand());
        }
        if (req.getCurrency() != null) {
            saveCurrencyConfig(req.getCurrency());
        }
        if (req.getTheme() != null) {
            saveThemeConfig(req.getTheme());
        }
        if (req.getFeatures() != null) {
            saveFeatureFlags(req.getFeatures());
        }
        if (req.getLocale() != null) {
            saveLocaleConfig(req.getLocale());
        }
        if (req.getStorage() != null) {
            saveStorageConfig(req.getStorage());
        }
        if (req.getHomeLayout() != null) {
            saveHomeLayout(req.getHomeLayout());
        }

        if (req.getServiceUrl() != null) {
            String url = validateSafeUrl(req.getServiceUrl(), "客服链接", true);
            upsert("service_url", "在线客服链接", url, "general", "C端在线客服跳转地址");
        }
        if (req.getApkDownloadUrl() != null) {
            String url = validateSafeUrl(req.getApkDownloadUrl(), "APK 下载地址", true);
            upsert("apk_download_url", "APK 下载地址", url, "general", "C端 APK 安装包地址");
        }
        if (req.getMinWithdrawAmount() != null) {
            if (req.getMinWithdrawAmount().compareTo(BigDecimal.ZERO) < 0) {
                throw new BizException(ErrorCode.PARAM_ERROR, "最低提现金额不能小于 0");
            }
            upsert("min_withdraw_amount", "最低提现金额", req.getMinWithdrawAmount().stripTrailingZeros().toPlainString(), "finance", "C端单笔最低提现金额");
        }
        if (req.getWithdrawFeeRate() != null) {
            validateRate(req.getWithdrawFeeRate(), "提现手续费率");
            upsert("withdraw_fee_rate", "提现手续费率", req.getWithdrawFeeRate().stripTrailingZeros().toPlainString(), "finance", "0~0.5之间小数");
        }
        if (req.getSafeDailyRate() != null) {
            if (req.getSafeDailyRate().compareTo(BigDecimal.ZERO) <= 0 || req.getSafeDailyRate().compareTo(MAX_RATE) >= 0) {
                throw new BizException(ErrorCode.PARAM_ERROR, "保险箱日利率必须在 0~0.5 之间");
            }
            upsert("safe_daily_rate", "保险箱日利率", req.getSafeDailyRate().stripTrailingZeros().toPlainString(), "finance", "保险箱每日结息比例");
        }
        if (req.getCheckinMinRecharge() != null) {
            if (req.getCheckinMinRecharge().compareTo(BigDecimal.ZERO) < 0) {
                throw new BizException(ErrorCode.PARAM_ERROR, "签到门槛充值额不能小于 0");
            }
            upsert("checkin_min_recharge", "签到最低充值门槛", req.getCheckinMinRecharge().stripTrailingZeros().toPlainString(), "activity", "签到领取所需充值门槛");
        }
        if (req.getLotteryFeeRate() != null) {
            validateRate(req.getLotteryFeeRate(), "彩票手续费率");
            upsert("lottery_fee_rate", "彩票手续费率", req.getLotteryFeeRate().stripTrailingZeros().toPlainString(), "game", "自研彩票下注手续费比例");
        }

        return getSiteConfigBundle();
    }

    public SiteSetupChecklistVO getSetupChecklist() {
        String siteName = sysConfigQueryApi.getString("site_name", "Game Next");
        String logoUrl = sysConfigQueryApi.getString("site_logo_url", "");
        boolean googleAuthEnabled = "true".equalsIgnoreCase(sysConfigQueryApi.getString("admin_google_auth_enabled", "false"));

        long enabledPayChannels = safeCount("SELECT COUNT(1) FROM finance_pay_channel WHERE status = 1");
        long enabledProviders = safeCount("SELECT COUNT(1) FROM game_provider WHERE status = 1");
        long enabledDomains = safeCount("SELECT COUNT(1) FROM ops_domain_pool WHERE status = 1");

        List<ChecklistItem> items = List.of(
                new ChecklistItem(
                        "SITE_NAME",
                        "自定义站点品牌名称",
                        StringUtils.hasText(siteName) && !"Game Next".equalsIgnoreCase(siteName.trim()),
                        "当前：" + siteName + "，建议修改为客户正式品牌名",
                        "/system/site-config"
                ),
                new ChecklistItem(
                        "SITE_LOGO",
                        "上传站点主 Logo 与 PWA 图标",
                        StringUtils.hasText(logoUrl),
                        StringUtils.hasText(logoUrl) ? "已配置专属 Logo" : "尚未上传专属 Logo，当前使用默认皇冠图标",
                        "/system/site-config"
                ),
                new ChecklistItem(
                        "PAY_CHANNEL",
                        "配置并启用至少 1 个支付通道",
                        enabledPayChannels > 0,
                        enabledPayChannels > 0 ? "已启用 " + enabledPayChannels + " 个支付通道" : "尚未启用任何充值/提现支付通道",
                        "/finance/channels"
                ),
                new ChecklistItem(
                        "GAME_PROVIDER",
                        "启用至少 1 个三方游戏厂商",
                        enabledProviders > 0,
                        enabledProviders > 0 ? "已启用 " + enabledProviders + " 个厂商" : "如客户需要三方游戏，请前往厂商管理配置密钥并启用",
                        "/game/providers"
                ),
                new ChecklistItem(
                        "DOMAIN_POOL",
                        "配置可用落地与防封主域名",
                        enabledDomains > 0,
                        enabledDomains > 0 ? "已配置 " + enabledDomains + " 个可用域名" : "尚未添加可用推广域名，请前往域名池配置",
                        "/ops/promotion-hub"
                ),
                new ChecklistItem(
                        "ADMIN_2FA",
                        "开启后台管理员谷歌二步登录 (2FA)",
                        googleAuthEnabled,
                        googleAuthEnabled ? "已强制开启管理员 2FA 登录保护" : "建议上线前在管理员管理页面开启二步验证",
                        "/system/users"
                )
        );

        int total = items.size();
        int completed = (int) items.stream().filter(ChecklistItem::completed).count();
        int percent = total == 0 ? 0 : Math.round(completed * 100f / total);
        return new SiteSetupChecklistVO(completed, total, percent, items);
    }

    public Map<String, Object> buildWebManifest() {
        SiteConfigBundleVO bundle = getSiteConfigBundle();
        BrandConfig brand = bundle.brand();
        String name = StringUtils.hasText(brand.pwaAppName()) ? brand.pwaAppName() : brand.siteName();
        String shortName = StringUtils.hasText(brand.pwaShortName()) ? brand.pwaShortName() : compactShortName(name);
        String icon192 = StringUtils.hasText(brand.pwaIcon192Url()) ? brand.pwaIcon192Url() : "/icons/icon-192.png";
        String icon512 = StringUtils.hasText(brand.pwaIcon512Url()) ? brand.pwaIcon512Url() : "/icons/icon-512.png";

        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("name", name);
        manifest.put("short_name", shortName);
        manifest.put("description", StringUtils.hasText(brand.brandTagline()) ? brand.brandTagline() : name);
        manifest.put("start_url", "/home?source=pwa");
        manifest.put("scope", "/");
        manifest.put("display", "standalone");
        manifest.put("orientation", "portrait");
        manifest.put("background_color", brand.pwaBgColor());
        manifest.put("theme_color", brand.pwaThemeColor());
        manifest.put("icons", List.of(
                Map.of("src", icon192, "sizes", "192x192", "type", inferImageMime(icon192), "purpose", "any"),
                Map.of("src", icon512, "sizes", "512x512", "type", inferImageMime(icon512), "purpose", "any"),
                Map.of("src", icon512, "sizes", "512x512", "type", inferImageMime(icon512), "purpose", "maskable")
        ));
        return manifest;
    }

    private void saveBrandConfig(SiteConfigSaveReq.BrandReq b) {
        if (b.getSiteName() != null) {
            String siteName = b.getSiteName().trim();
            if (!StringUtils.hasText(siteName) || siteName.length() > 64) {
                throw new BizException(ErrorCode.PARAM_ERROR, "站点名称不能为空且长度不超过 64 字符");
            }
            upsert("site_name", "站点名称", siteName, "general", "全站主品牌名称");
        }
        if (b.getBrandTagline() != null) {
            String tagline = b.getBrandTagline().trim();
            if (tagline.length() > 120) {
                throw new BizException(ErrorCode.PARAM_ERROR, "品牌标语长度不能超过 120 字符");
            }
            upsert("site_brand_tagline", "品牌标语", tagline, "brand", "C端首页与落地页副标题标语");
        }
        if (b.getSiteLogoUrl() != null) {
            String url = validateSafeUrl(b.getSiteLogoUrl(), "站点 Logo URL", true);
            upsert("site_logo_url", "站点 Logo URL", url, "brand", "留空则展示默认皇冠徽标");
        }
        if (b.getSiteFaviconUrl() != null) {
            String url = validateSafeUrl(b.getSiteFaviconUrl(), "Favicon URL", true);
            upsert("site_favicon_url", "站点 Favicon URL", url, "brand", "浏览器标签页图标");
        }
        if (b.getCopyright() != null) {
            String copyright = b.getCopyright().trim();
            if (copyright.length() > 200) {
                throw new BizException(ErrorCode.PARAM_ERROR, "版权声明长度不能超过 200 字符");
            }
            upsert("site_copyright", "版权声明", copyright, "brand", "页脚版权信息");
        }
        if (b.getPwaAppName() != null) {
            String appName = b.getPwaAppName().trim();
            if (appName.length() > 64) {
                throw new BizException(ErrorCode.PARAM_ERROR, "PWA 应用全称长度不能超过 64 字符");
            }
            upsert("pwa_app_name", "PWA 应用全称", appName, "brand", "安装到桌面时的完整应用名称");
        }
        if (b.getPwaShortName() != null) {
            String shortName = b.getPwaShortName().trim();
            if (shortName.length() > 24) {
                throw new BizException(ErrorCode.PARAM_ERROR, "PWA 短名称长度不能超过 24 字符");
            }
            upsert("pwa_short_name", "PWA 应用短名", shortName, "brand", "桌面图标下方短名称");
        }
        if (b.getPwaThemeColor() != null) {
            String color = validateHexColor(b.getPwaThemeColor(), "PWA 主题色", false);
            upsert("pwa_theme_color", "PWA 主题色", color, "brand", "状态栏与浏览器顶栏主题色");
        }
        if (b.getPwaBgColor() != null) {
            String color = validateHexColor(b.getPwaBgColor(), "PWA 启动背景色", false);
            upsert("pwa_bg_color", "PWA 启动背景色", color, "brand", "启动画面背景色");
        }
        if (b.getPwaIcon192Url() != null) {
            String url = validateSafeUrl(b.getPwaIcon192Url(), "PWA 192px 图标", true);
            upsert("pwa_icon_192_url", "PWA 192px 图标", url, "brand", "192x192 PNG 图标");
        }
        if (b.getPwaIcon512Url() != null) {
            String url = validateSafeUrl(b.getPwaIcon512Url(), "PWA 512px 图标", true);
            upsert("pwa_icon_512_url", "PWA 512px 图标", url, "brand", "512x512 PNG 图标");
        }
    }

    private void saveCurrencyConfig(SiteConfigSaveReq.CurrencyReq c) {
        if (c.getCode() != null) {
            String code = c.getCode().trim().toUpperCase(Locale.ROOT);
            if (!StringUtils.hasText(code) || code.length() > 10 || !code.matches("^[A-Z0-9_]+$")) {
                throw new BizException(ErrorCode.PARAM_ERROR, "币种代码须为 1~10 位大写字母/数字");
            }
            upsert("site_currency_code", "站点币种代码", code, "currency", "ISO 币种代码");
        }
        if (c.getSymbol() != null) {
            String symbol = c.getSymbol().trim();
            if (!StringUtils.hasText(symbol) || symbol.length() > 8) {
                throw new BizException(ErrorCode.PARAM_ERROR, "币种符号不能为空且不超过 8 字符");
            }
            upsert("site_currency_symbol", "站点币种符号", symbol, "currency", "货币展示符号");
        }
        if (c.getDecimals() != null) {
            if (c.getDecimals() < 0 || c.getDecimals() > 2) {
                throw new BizException(ErrorCode.PARAM_ERROR, "币种小数位数仅支持 0、1、2");
            }
            upsert("site_currency_decimals", "币种小数位数", String.valueOf(c.getDecimals()), "currency", "允许 0~2 位小数");
        }
        if (c.getPosition() != null) {
            String pos = c.getPosition().trim().toUpperCase(Locale.ROOT);
            if (!ALLOWED_CURRENCY_POSITIONS.contains(pos)) {
                throw new BizException(ErrorCode.PARAM_ERROR, "币种符号位置仅支持 PREFIX 或 SUFFIX");
            }
            upsert("site_currency_position", "币种符号位置", pos, "currency", "PREFIX 前缀或 SUFFIX 后缀");
        }
        if (c.getQuickRechargeAmounts() != null) {
            String csv = validateAndJoinAmounts(c.getQuickRechargeAmounts(), "充值快捷筹码");
            upsert("site_quick_recharge_amounts", "充值快捷筹码", csv, "currency", "英文逗号分隔的数字列表");
        }
        if (c.getQuickBetAmounts() != null) {
            String csv = validateAndJoinAmounts(c.getQuickBetAmounts(), "投注快捷筹码");
            upsert("site_quick_bet_amounts", "投注快捷筹码", csv, "currency", "英文逗号分隔的数字列表");
        }
        if (c.getUsdtExchangeRate() != null) {
            BigDecimal rate = c.getUsdtExchangeRate();
            if (rate.compareTo(MIN_USDT_EXCHANGE_RATE) < 0 || rate.compareTo(MAX_USDT_EXCHANGE_RATE) > 0) {
                throw new BizException(ErrorCode.PARAM_ERROR, "USDT 兑换汇率必须在 0.0001 ~ 1000000 之间");
            }
            if (rate.stripTrailingZeros().scale() > 6) {
                throw new BizException(ErrorCode.PARAM_ERROR, "USDT 兑换汇率最多支持 6 位小数");
            }
            String existingRaw = sysConfigQueryApi.getString("site_usdt_exchange_rate", null);
            String existingUpdatedAt = sysConfigQueryApi.getString("site_usdt_rate_updated_at", "");
            BigDecimal existingRate = null;
            if (StringUtils.hasText(existingRaw)) {
                try {
                    existingRate = new BigDecimal(existingRaw.trim());
                } catch (NumberFormatException ignored) {
                }
            }
            boolean rateChanged = (existingRate == null || existingRate.compareTo(rate) != 0);
            String formatted = rate.stripTrailingZeros().toPlainString();
            upsert("site_usdt_exchange_rate", "USDT兑换本位币参考汇率", formatted, "currency", "1 USDT 等于多少站点本位币，范围 0.0001~1000000");
            if (rateChanged || !StringUtils.hasText(existingUpdatedAt)) {
                String updatedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
                upsert("site_usdt_rate_updated_at", "USDT汇率最后更新时间", updatedAt, "currency", "UTC ISO-8601 时间戳，后台修改汇率时自动更新");
            }
        }
    }

    private void saveThemeConfig(SiteConfigSaveReq.ThemeReq t) {
        if (t.getPreset() != null) {
            String preset = t.getPreset().trim().toLowerCase(Locale.ROOT);
            if (!ALLOWED_THEME_PRESETS.contains(preset)) {
                throw new BizException(ErrorCode.PARAM_ERROR, "不支持的皮肤预设：" + preset);
            }
            upsert("site_theme_preset", "C端预设皮肤", preset, "theme", "内置 4 套主题预设");
        }
        if (t.getTokens() != null) {
            SiteConfigSaveReq.ThemeTokensReq tk = t.getTokens();
            Map<String, Object> tokenMap = new LinkedHashMap<>();
            if (StringUtils.hasText(tk.getPrimaryColor())) {
                tokenMap.put("primaryColor", validateHexColor(tk.getPrimaryColor(), "自定义主色", false));
            }
            if (StringUtils.hasText(tk.getAccentColor())) {
                tokenMap.put("accentColor", validateHexColor(tk.getAccentColor(), "自定义强调色", false));
            }
            if (tk.getCardRadius() != null) {
                if (tk.getCardRadius() < 0 || tk.getCardRadius() > 32) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "卡片圆角须在 0~32 像素之间");
                }
                tokenMap.put("cardRadius", tk.getCardRadius());
            }
            upsert("site_theme_tokens_json", "自定义主题覆写JSON", toJson(tokenMap), "theme", "支持 primaryColor / accentColor / cardRadius");
        }
    }

    private void saveFeatureFlags(SiteConfigSaveReq.FeatureFlagsReq f) {
        FeatureFlagsConfig current = parseFeatureFlags(
                sysConfigQueryApi.getString("site_feature_flags_json", "{}")
        );
        String registerMode = current.registerMode();
        if (f.getRegisterMode() != null) {
            String mode = f.getRegisterMode().trim().toUpperCase(Locale.ROOT);
            if (!ALLOWED_REGISTER_MODES.contains(mode)) {
                throw new BizException(ErrorCode.PARAM_ERROR, "不支持的注册模式：" + mode);
            }
            registerMode = mode;
        }
        List<String> withdrawTypes = current.enabledWithdrawTypes();
        if (f.getEnabledWithdrawTypes() != null) {
            Set<String> valid = new LinkedHashSet<>();
            for (String item : f.getEnabledWithdrawTypes()) {
                if (item == null) continue;
                String code = item.trim().toUpperCase(Locale.ROOT);
                if (!ALLOWED_WITHDRAW_TYPES.contains(code)) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "不支持的提现方式：" + code);
                }
                valid.add(code);
            }
            if (valid.isEmpty()) {
                throw new BizException(ErrorCode.PARAM_ERROR, "请至少保留 1 种提现方式");
            }
            withdrawTypes = new ArrayList<>(valid);
        }

        FeatureFlagsConfig merged = new FeatureFlagsConfig(
                f.getEnableLottery() != null ? f.getEnableLottery() : current.enableLottery(),
                f.getEnableThirdGames() != null ? f.getEnableThirdGames() : current.enableThirdGames(),
                f.getEnableSafe() != null ? f.getEnableSafe() : current.enableSafe(),
                f.getEnableMall() != null ? f.getEnableMall() : current.enableMall(),
                f.getEnableChampionship() != null ? f.getEnableChampionship() : current.enableChampionship(),
                f.getEnableAgentApply() != null ? f.getEnableAgentApply() : current.enableAgentApply(),
                f.getEnablePwaBanner() != null ? f.getEnablePwaBanner() : current.enablePwaBanner(),
                f.getEnableLiveChat() != null ? f.getEnableLiveChat() : current.enableLiveChat(),
                registerMode,
                f.getRequireInviteCode() != null ? f.getRequireInviteCode() : current.requireInviteCode(),
                withdrawTypes
        );
        upsert("site_feature_flags_json", "站点功能开关矩阵JSON", toJson(merged), "feature", "前后端双端拦截生效的功能开关与注册/提现策略");
    }

    private void upsert(String key, String name, String value, String group, String remark) {
        sysConfigMutationApi.upsertValue(key, name, value == null ? "" : value, group, remark);
    }

    private long safeCount(String sql) {
        try {
            Long cnt = jdbcTemplate.queryForObject(sql, Long.class);
            return cnt == null ? 0L : cnt;
        } catch (Exception ex) {
            log.warn("开站检查统计查询失败: sql={}, err={}", sql, ex.getMessage());
            return 0L;
        }
    }

    private String validateHexColor(String raw, String label, boolean allowEmpty) {
        String trimmed = raw == null ? "" : raw.trim();
        if (!StringUtils.hasText(trimmed)) {
            if (allowEmpty) return "";
            throw new BizException(ErrorCode.PARAM_ERROR, label + "不能为空");
        }
        if (!HEX_COLOR_PATTERN.matcher(trimmed).matches()) {
            throw new BizException(ErrorCode.PARAM_ERROR, label + "必须为 6 位 Hex 颜色值（如 #d4af37）");
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    private String validateSafeUrl(String raw, String label, boolean allowEmpty) {
        String trimmed = raw == null ? "" : raw.trim();
        if (!StringUtils.hasText(trimmed)) {
            if (allowEmpty) return "";
            throw new BizException(ErrorCode.PARAM_ERROR, label + "不能为空");
        }
        if (trimmed.length() > 512) {
            throw new BizException(ErrorCode.PARAM_ERROR, label + "长度不能超过 512 字符");
        }
        if (trimmed.contains("\\") || trimmed.chars().anyMatch(ch -> ch < 0x20 || ch == 0x7F)) {
            throw new BizException(ErrorCode.PARAM_ERROR, label + "包含非法字符");
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        boolean isRelativeSafe = trimmed.startsWith("/") && !trimmed.startsWith("//");
        boolean isHttpSafe = lower.startsWith("http://") || lower.startsWith("https://");
        if (!isRelativeSafe && !isHttpSafe) {
            throw new BizException(ErrorCode.PARAM_ERROR, label + "仅支持站内相对路径（/开头）或 http(s):// 地址");
        }
        return trimmed;
    }

    private String inferImageMime(String url) {
        if (!StringUtils.hasText(url)) return "image/png";
        String lower = url.toLowerCase(Locale.ROOT);
        int qIdx = lower.indexOf('?');
        if (qIdx > 0) lower = lower.substring(0, qIdx);
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".ico")) return "image/x-icon";
        return "image/png";
    }

    private void validateRate(BigDecimal rate, String label) {
        if (rate.compareTo(BigDecimal.ZERO) < 0 || rate.compareTo(MAX_RATE) >= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, label + "必须在 0~0.5 之间");
        }
    }

    private String validateAndJoinAmounts(List<BigDecimal> amounts, String label) {
        if (amounts.isEmpty() || amounts.size() > 10) {
            throw new BizException(ErrorCode.PARAM_ERROR, label + "数量须在 1~10 项之间");
        }
        List<String> valid = new ArrayList<>();
        for (BigDecimal amt : amounts) {
            if (amt == null || amt.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BizException(ErrorCode.PARAM_ERROR, label + "必须为大于 0 的数字");
            }
            valid.add(amt.stripTrailingZeros().toPlainString());
        }
        return String.join(",", valid);
    }

    private ThemeTokens parseThemeTokens(String json) {
        if (!StringUtils.hasText(json)) {
            return new ThemeTokens(null, null, null);
        }
        try {
            Map<String, Object> map = objectMapper.readValue(json, new TypeReference<>() {});
            String primary = safeHex(map.get("primaryColor"));
            String accent = safeHex(map.get("accentColor"));
            Integer radius = null;
            Object rawRadius = map.get("cardRadius");
            if (rawRadius instanceof Number num) {
                int v = num.intValue();
                if (v >= 0 && v <= 32) {
                    radius = v;
                }
            }
            return new ThemeTokens(primary, accent, radius);
        } catch (Exception ex) {
            log.warn("解析 site_theme_tokens_json 失败，已忽略覆写: {}", ex.getMessage());
            return new ThemeTokens(null, null, null);
        }
    }

    private FeatureFlagsConfig parseFeatureFlags(String json) {
        boolean enableLottery = true;
        boolean enableThirdGames = true;
        boolean enableSafe = true;
        boolean enableMall = true;
        boolean enableChampionship = true;
        boolean enableAgentApply = true;
        boolean enablePwaBanner = true;
        boolean enableLiveChat = true;
        String registerMode = "ALL";
        boolean requireInviteCode = false;
        List<String> withdrawTypes = DEFAULT_WITHDRAW_TYPES;

        if (StringUtils.hasText(json)) {
            try {
                Map<String, Object> map = objectMapper.readValue(json, new TypeReference<>() {});
                enableLottery = readBool(map, "enableLottery", true);
                enableThirdGames = readBool(map, "enableThirdGames", true);
                enableSafe = readBool(map, "enableSafe", true);
                enableMall = readBool(map, "enableMall", true);
                enableChampionship = readBool(map, "enableChampionship", true);
                enableAgentApply = readBool(map, "enableAgentApply", true);
                enablePwaBanner = readBool(map, "enablePwaBanner", true);
                enableLiveChat = readBool(map, "enableLiveChat", true);
                requireInviteCode = readBool(map, "requireInviteCode", false);
                Object modeObj = map.get("registerMode");
                if (modeObj instanceof String s && ALLOWED_REGISTER_MODES.contains(s.trim().toUpperCase(Locale.ROOT))) {
                    registerMode = s.trim().toUpperCase(Locale.ROOT);
                }
                Object wtObj = map.get("enabledWithdrawTypes");
                if (wtObj instanceof List<?> list && !list.isEmpty()) {
                    List<String> parsed = list.stream()
                            .filter(String.class::isInstance)
                            .map(v -> ((String) v).trim().toUpperCase(Locale.ROOT))
                            .filter(ALLOWED_WITHDRAW_TYPES::contains)
                            .distinct()
                            .toList();
                    if (!parsed.isEmpty()) {
                        withdrawTypes = parsed;
                    }
                }
            } catch (Exception ex) {
                log.warn("解析 site_feature_flags_json 失败，已降级全开启: {}", ex.getMessage());
            }
        }
        return new FeatureFlagsConfig(
                enableLottery, enableThirdGames, enableSafe, enableMall,
                enableChampionship, enableAgentApply, enablePwaBanner, enableLiveChat,
                registerMode, requireInviteCode, withdrawTypes
        );
    }

    private boolean readBool(Map<String, Object> map, String key, boolean fallback) {
        Object val = map.get(key);
        if (val instanceof Boolean b) return b;
        if (val instanceof String s) return Boolean.parseBoolean(s);
        return fallback;
    }

    private List<BigDecimal> parseDecimalList(String csv, List<BigDecimal> fallback) {
        if (!StringUtils.hasText(csv)) {
            return fallback;
        }
        try {
            List<BigDecimal> parsed = Arrays.stream(csv.split(","))
                    .map(String::trim)
                    .filter(StringUtils::hasText)
                    .map(BigDecimal::new)
                    .filter(d -> d.compareTo(BigDecimal.ZERO) > 0)
                    .collect(Collectors.toList());
            return parsed.isEmpty() ? fallback : parsed;
        } catch (Exception ex) {
            return fallback;
        }
    }

    private int parseIntBounded(String raw, int fallback, int min, int max) {
        try {
            int val = Integer.parseInt(raw.trim());
            return Math.max(min, Math.min(max, val));
        } catch (Exception ex) {
            return fallback;
        }
    }

    private String normalizeHexOrDefault(String raw, String fallback) {
        if (StringUtils.hasText(raw) && HEX_COLOR_PATTERN.matcher(raw.trim()).matches()) {
            return raw.trim().toLowerCase(Locale.ROOT);
        }
        return fallback;
    }

    private String safeHex(Object val) {
        if (val instanceof String s && HEX_COLOR_PATTERN.matcher(s.trim()).matches()) {
            return s.trim().toLowerCase(Locale.ROOT);
        }
        return null;
    }

    private BigDecimal nonNegativeOrDefault(BigDecimal val, BigDecimal fallback) {
        return (val == null || val.compareTo(BigDecimal.ZERO) < 0) ? fallback : val;
    }

    private BigDecimal positiveOrDefault(BigDecimal val, BigDecimal fallback) {
        return (val == null || val.compareTo(BigDecimal.ZERO) <= 0) ? fallback : val;
    }

    private BigDecimal rateOrDefault(BigDecimal val, BigDecimal fallback) {
        return (val == null || val.compareTo(BigDecimal.ZERO) < 0 || val.compareTo(MAX_RATE) >= 0) ? fallback : val;
    }

    private String compactShortName(String name) {
        if (!StringUtils.hasText(name)) return "GameNext";
        String compact = name.replaceAll("\\s+", "");
        return compact.length() > 12 ? compact.substring(0, 12) : compact;
    }

    private LocaleConfig readLocaleConfig() {
        String rawEnabled = sysConfigQueryApi.getString("site_enabled_langs", "zh-CN,en-US");
        List<String> enabled = Arrays.stream(rawEnabled.split(","))
                .map(String::trim)
                .filter(s -> SysI18nMessageService.LOCALE_PATTERN.matcher(s).matches())
                .distinct()
                .toList();
        if (enabled.isEmpty()) {
            enabled = List.of("zh-CN", "en-US");
        }
        String defaultLang = sysConfigQueryApi.getString("site_default_lang", "zh-CN").trim();
        if (!enabled.contains(defaultLang)) {
            defaultLang = enabled.get(0);
        }
        String timezone = sysConfigQueryApi.getString("site_timezone", "Asia/Shanghai").trim();
        try {
            ZoneId.of(timezone);
        } catch (Exception ex) {
            timezone = "Asia/Shanghai";
        }
        String h5BaseUrl = sysConfigQueryApi.getString("site_h5_base_url", "");
        return new LocaleConfig(defaultLang, enabled, timezone, h5BaseUrl);
    }

    private StorageConfig readStorageConfigMasked() {
        String provider = sysConfigQueryApi.getString("storage_provider", "LOCAL").trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_STORAGE_PROVIDERS.contains(provider)) {
            provider = "LOCAL";
        }
        String endpoint = sysConfigQueryApi.getString("storage_s3_endpoint", "");
        String bucket = sysConfigQueryApi.getString("storage_s3_bucket", "");
        String region = sysConfigQueryApi.getString("storage_s3_region", "auto");
        String accessKey = sysConfigQueryApi.getString("storage_s3_access_key", "");
        String secretKey = sysConfigQueryApi.getString("storage_s3_secret_key", "");
        String cdnBaseUrl = sysConfigQueryApi.getString("storage_cdn_base_url", "");
        boolean hasSecret = StringUtils.hasText(secretKey);
        String masked = !hasSecret ? "" : (secretKey.length() <= 4 ? "****" : "****" + secretKey.substring(secretKey.length() - 4));
        return new StorageConfig(provider, endpoint, bucket, region, accessKey, masked, hasSecret, cdnBaseUrl);
    }

    private List<HomeSectionConfig> readHomeLayout() {
        String json = sysConfigQueryApi.getString("site_home_layout_json", null);
        if (!StringUtils.hasText(json)) {
            return DEFAULT_HOME_LAYOUT;
        }
        try {
            List<Map<String, Object>> list = objectMapper.readValue(json, new TypeReference<>() {});
            Map<String, HomeSectionConfig> byKey = new LinkedHashMap<>();
            for (Map<String, Object> item : list) {
                Object rawKey = item.get("key");
                if (!(rawKey instanceof String key) || !HOME_SECTION_TITLES.containsKey(key)) {
                    continue;
                }
                boolean visible = readBool(item, "visible", true);
                int sort = item.get("sortOrder") instanceof Number n ? n.intValue() : (byKey.size() + 1);
                byKey.putIfAbsent(key, new HomeSectionConfig(key, HOME_SECTION_TITLES.get(key), visible, sort));
            }
            for (HomeSectionConfig def : DEFAULT_HOME_LAYOUT) {
                byKey.putIfAbsent(def.key(), new HomeSectionConfig(def.key(), def.title(), def.visible(), def.sortOrder() + 100));
            }
            List<HomeSectionConfig> sorted = new ArrayList<>(byKey.values());
            sorted.sort(Comparator.comparingInt(HomeSectionConfig::sortOrder));
            List<HomeSectionConfig> normalized = new ArrayList<>();
            for (int i = 0; i < sorted.size(); i++) {
                HomeSectionConfig s = sorted.get(i);
                normalized.add(new HomeSectionConfig(s.key(), s.title(), s.visible(), i + 1));
            }
            return normalized;
        } catch (Exception ex) {
            log.warn("解析 site_home_layout_json 失败，使用默认 8 楼层: {}", ex.getMessage());
            return DEFAULT_HOME_LAYOUT;
        }
    }

    private void saveLocaleConfig(SiteConfigSaveReq.LocaleReq l) {
        List<String> enabled = readLocaleConfig().enabledLangs();
        if (l.getEnabledLangs() != null) {
            List<String> clean = new ArrayList<>();
            for (String lang : l.getEnabledLangs()) {
                if (!StringUtils.hasText(lang)) continue;
                String t = lang.trim();
                if (!SysI18nMessageService.LOCALE_PATTERN.matcher(t).matches()) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "非法语种代码：" + t);
                }
                if (!ALLOWED_LOCALES.contains(t)) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "当前版本仅支持语种：zh-CN / en-US / pt-BR / vi-VN / hi-IN，不支持：" + t);
                }
                if (!clean.contains(t)) {
                    clean.add(t);
                }
            }
            if (clean.isEmpty()) {
                throw new BizException(ErrorCode.PARAM_ERROR, "请至少启用 1 种语言");
            }
            enabled = clean;
            upsert("site_enabled_langs", "站点启用语言列表", String.join(",", enabled), "locale", "英文逗号分隔");
        }
        if (l.getDefaultLang() != null) {
            String def = l.getDefaultLang().trim();
            if (!enabled.contains(def)) {
                throw new BizException(ErrorCode.PARAM_ERROR, "默认语言必须在启用语言列表中：" + def);
            }
            upsert("site_default_lang", "站点默认语言", def, "locale", "必须在 site_enabled_langs 中");
        }
        if (l.getTimezone() != null) {
            String tz = l.getTimezone().trim();
            try {
                ZoneId.of(tz);
            } catch (Exception ex) {
                throw new BizException(ErrorCode.PARAM_ERROR, "非法 IANA 时区：" + tz);
            }
            upsert("site_timezone", "站点展示时区", tz, "locale", "标准 IANA 时区 ID");
        }
        if (l.getH5BaseUrl() != null) {
            String url = validateSafeUrl(l.getH5BaseUrl(), "H5 预览基准域名", true);
            upsert("site_h5_base_url", "H5 预览基准域名", url, "locale", "留空回退本地预览地址");
        }
    }

    private void saveStorageConfig(SiteConfigSaveReq.StorageReq s) {
        String existingProvider = sysConfigQueryApi.getString("storage_provider", "LOCAL").trim().toUpperCase(Locale.ROOT);
        String existingEndpoint = sysConfigQueryApi.getString("storage_s3_endpoint", "");
        String existingBucket = sysConfigQueryApi.getString("storage_s3_bucket", "");
        String existingAccessKey = sysConfigQueryApi.getString("storage_s3_access_key", "");
        String existingSecretKey = sysConfigQueryApi.getString("storage_s3_secret_key", "");
        String existingMasked = !StringUtils.hasText(existingSecretKey)
                ? ""
                : (existingSecretKey.length() <= 4 ? "****" : "****" + existingSecretKey.substring(existingSecretKey.length() - 4));

        String effectiveProvider = existingProvider;
        if (s.getProvider() != null) {
            String provider = s.getProvider().trim().toUpperCase(Locale.ROOT);
            if (!ALLOWED_STORAGE_PROVIDERS.contains(provider)) {
                throw new BizException(ErrorCode.PARAM_ERROR, "存储模式仅支持 LOCAL 或 S3");
            }
            effectiveProvider = provider;
        }
        String effectiveEndpoint = s.getS3Endpoint() != null ? s.getS3Endpoint().trim() : existingEndpoint;
        String effectiveBucket = s.getS3Bucket() != null ? s.getS3Bucket().trim() : existingBucket;
        String effectiveAccessKey = s.getS3AccessKey() != null ? s.getS3AccessKey().trim() : existingAccessKey;
        String effectiveSecretKey = existingSecretKey;
        boolean shouldUpdateSecret = false;
        if (s.getS3SecretKey() != null) {
            String incoming = s.getS3SecretKey().trim();
            if (StringUtils.hasText(incoming)
                    && !incoming.equals(existingMasked)
                    && !AuditSnapshotSanitizer.isMaskedPlaceholder(incoming)) {
                effectiveSecretKey = incoming;
                shouldUpdateSecret = true;
            }
        }

        if (StringUtils.hasText(effectiveEndpoint)) {
            PublicUrlGuard.assertSafePublicHttpsUrl(effectiveEndpoint, "S3 端点");
        }
        if (StringUtils.hasText(effectiveBucket) && (!effectiveBucket.matches("^[a-zA-Z0-9._-]{1,100}$") || effectiveBucket.contains(".."))) {
            throw new BizException(ErrorCode.PARAM_ERROR, "Bucket 名称格式非法");
        }
        if ("S3".equals(effectiveProvider)) {
            if (!StringUtils.hasText(effectiveEndpoint) || !StringUtils.hasText(effectiveBucket)
                    || !StringUtils.hasText(effectiveAccessKey) || !StringUtils.hasText(effectiveSecretKey)) {
                throw new BizException(ErrorCode.PARAM_ERROR, "启用 S3 云存储前请填写完整的 Endpoint / Bucket / AccessKey / SecretKey");
            }
        }
        if (s.getCdnBaseUrl() != null && StringUtils.hasText(s.getCdnBaseUrl().trim())) {
            PublicUrlGuard.assertSafePublicHttpsUrl(s.getCdnBaseUrl().trim(), "CDN 访问域名");
        }

        if (s.getProvider() != null) {
            upsert("storage_provider", "文件存储模式", effectiveProvider, "storage", "可选 LOCAL 或 S3");
        }
        if (s.getS3Endpoint() != null) {
            upsert("storage_s3_endpoint", "S3 兼容端点", effectiveEndpoint, "storage", "R2/S3/OSS S3端点");
        }
        if (s.getS3Bucket() != null) {
            upsert("storage_s3_bucket", "S3 存储桶名称", effectiveBucket, "storage", "Bucket 名称");
        }
        if (s.getS3Region() != null) {
            upsert("storage_s3_region", "S3 区域", s.getS3Region().trim(), "storage", "区域代码");
        }
        if (s.getS3AccessKey() != null && !AuditSnapshotSanitizer.isMaskedPlaceholder(s.getS3AccessKey())) {
            upsert("storage_s3_access_key", "S3 Access Key", effectiveAccessKey, "storage", "访问密钥 ID");
        }
        if (shouldUpdateSecret) {
            upsert("storage_s3_secret_key", "S3 Secret Key", effectiveSecretKey, "storage", "访问密钥 Secret");
        }
        if (s.getCdnBaseUrl() != null) {
            upsert("storage_cdn_base_url", "CDN 对外访问域名", s.getCdnBaseUrl().trim(), "storage", "CDN 加速域名");
        }
    }

    private void saveHomeLayout(List<SiteConfigSaveReq.HomeSectionReq> sections) {
        if (sections.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "首页楼层布局不能为空");
        }
        Map<String, HomeSectionConfig> byKey = new LinkedHashMap<>();
        int idx = 1;
        for (SiteConfigSaveReq.HomeSectionReq req : sections) {
            if (req == null || !StringUtils.hasText(req.getKey())) continue;
            String key = req.getKey().trim();
            if (!HOME_SECTION_TITLES.containsKey(key)) {
                throw new BizException(ErrorCode.PARAM_ERROR, "不支持的首页楼层：" + key);
            }
            boolean visible = req.getVisible() == null || req.getVisible();
            int order = req.getSortOrder() != null ? req.getSortOrder() : idx;
            byKey.putIfAbsent(key, new HomeSectionConfig(key, HOME_SECTION_TITLES.get(key), visible, order));
            idx++;
        }
        for (HomeSectionConfig def : DEFAULT_HOME_LAYOUT) {
            byKey.putIfAbsent(def.key(), new HomeSectionConfig(def.key(), def.title(), def.visible(), def.sortOrder() + 100));
        }
        List<HomeSectionConfig> sorted = new ArrayList<>(byKey.values());
        sorted.sort(Comparator.comparingInt(HomeSectionConfig::sortOrder));
        List<HomeSectionConfig> normalized = new ArrayList<>();
        for (int i = 0; i < sorted.size(); i++) {
            HomeSectionConfig s = sorted.get(i);
            normalized.add(new HomeSectionConfig(s.key(), s.title(), s.visible(), i + 1));
        }
        upsert("site_home_layout_json", "C端首页楼层布局JSON", toJson(normalized), "layout", "控制首页 8 个楼层的显隐与排序");
    }

    private void assertSafePublicStorageUrl(String raw, String label) {
        PublicUrlGuard.assertSafePublicHttpsUrl(raw, label);
    }

    @Override
    public String targetType() {
        return "SITE_CONFIG";
    }

    @Override
    public String captureSnapshot(String targetId) {
        return AuditSnapshotSanitizer.sanitizeToJson(objectMapper, getSiteConfigBundle());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RollbackResult rollback(String targetId, String beforeJson) {
        String currentSnapshot = captureSnapshot("GLOBAL");
        List<String> preservedSecretFields = new ArrayList<>();
        SiteConfigSaveReq req = new SiteConfigSaveReq();
        try {
            JsonNode root = objectMapper.readTree(beforeJson);
            if (root.has("brand") && root.get("brand").isObject()) {
                req.setBrand(objectMapper.treeToValue(root.get("brand"), SiteConfigSaveReq.BrandReq.class));
            }
            if (root.has("currency") && root.get("currency").isObject()) {
                req.setCurrency(objectMapper.treeToValue(root.get("currency"), SiteConfigSaveReq.CurrencyReq.class));
            }
            if (root.has("theme") && root.get("theme").isObject()) {
                req.setTheme(objectMapper.treeToValue(root.get("theme"), SiteConfigSaveReq.ThemeReq.class));
            }
            if (root.has("features") && root.get("features").isObject()) {
                req.setFeatures(objectMapper.treeToValue(root.get("features"), SiteConfigSaveReq.FeatureFlagsReq.class));
            }
            if (root.has("locale") && root.get("locale").isObject()) {
                req.setLocale(objectMapper.treeToValue(root.get("locale"), SiteConfigSaveReq.LocaleReq.class));
            }
            if (root.has("storage") && root.get("storage").isObject()) {
                JsonNode storageNode = root.get("storage");
                SiteConfigSaveReq.StorageReq sr = new SiteConfigSaveReq.StorageReq();
                if (storageNode.hasNonNull("provider")) sr.setProvider(storageNode.get("provider").asText());
                if (storageNode.hasNonNull("s3Endpoint")) sr.setS3Endpoint(storageNode.get("s3Endpoint").asText());
                if (storageNode.hasNonNull("s3Bucket")) sr.setS3Bucket(storageNode.get("s3Bucket").asText());
                if (storageNode.hasNonNull("s3Region")) sr.setS3Region(storageNode.get("s3Region").asText());
                if (storageNode.hasNonNull("cdnBaseUrl")) sr.setCdnBaseUrl(storageNode.get("cdnBaseUrl").asText());
                if (storageNode.hasNonNull("s3AccessKey")) {
                    String ak = storageNode.get("s3AccessKey").asText();
                    if (AuditSnapshotSanitizer.isMaskedPlaceholder(ak)) {
                        preservedSecretFields.add("storage.s3AccessKey");
                    } else {
                        sr.setS3AccessKey(ak);
                    }
                }
                if (storageNode.hasNonNull("s3SecretKeyMasked")) {
                    String sk = storageNode.get("s3SecretKeyMasked").asText();
                    if (AuditSnapshotSanitizer.isMaskedPlaceholder(sk)) {
                        preservedSecretFields.add("storage.s3SecretKey");
                    }
                } else if (storageNode.hasNonNull("s3SecretKey")) {
                    String sk = storageNode.get("s3SecretKey").asText();
                    if (AuditSnapshotSanitizer.isMaskedPlaceholder(sk)) {
                        preservedSecretFields.add("storage.s3SecretKey");
                    } else {
                        sr.setS3SecretKey(sk);
                    }
                }
                req.setStorage(sr);
            }
            if (root.has("homeLayout") && root.get("homeLayout").isArray()) {
                List<SiteConfigSaveReq.HomeSectionReq> sections = objectMapper.convertValue(
                        root.get("homeLayout"), new TypeReference<>() {});
                req.setHomeLayout(sections);
            }
            if (root.hasNonNull("serviceUrl")) req.setServiceUrl(root.get("serviceUrl").asText());
            if (root.hasNonNull("apkDownloadUrl")) req.setApkDownloadUrl(root.get("apkDownloadUrl").asText());
            if (root.hasNonNull("minWithdrawAmount")) req.setMinWithdrawAmount(root.get("minWithdrawAmount").decimalValue());
            if (root.hasNonNull("withdrawFeeRate")) req.setWithdrawFeeRate(root.get("withdrawFeeRate").decimalValue());
            if (root.hasNonNull("safeDailyRate")) req.setSafeDailyRate(root.get("safeDailyRate").decimalValue());
            if (root.hasNonNull("checkinMinRecharge")) req.setCheckinMinRecharge(root.get("checkinMinRecharge").decimalValue());
            if (root.hasNonNull("lotteryFeeRate")) req.setLotteryFeeRate(root.get("lotteryFeeRate").decimalValue());
        } catch (Exception ex) {
            throw new BizException(ErrorCode.BIZ_ERROR, "解析站点配置快照失败: " + ex.getMessage());
        }
        SiteConfigBundleVO after = applySiteConfigBundle(req);
        String afterJson = AuditSnapshotSanitizer.sanitizeToJson(objectMapper, after);
        return new RollbackResult(currentSnapshot, afterJson, preservedSecretFields);
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "配置序列化失败");
        }
    }
}
