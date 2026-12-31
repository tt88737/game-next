package com.gamenext.system.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.SysConfigMutationApi;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.system.dto.SiteConfigBundleVO;
import com.gamenext.system.dto.SiteConfigSaveReq;
import com.gamenext.system.dto.SiteSetupChecklistVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SiteConfigServiceTest {

    private Map<String, String> store;
    private SiteConfigService service;
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        store = new HashMap<>();
        SysConfigQueryApi queryApi = new SysConfigQueryApi() {
            @Override
            public String getString(String key, String defaultValue) {
                String v = store.get(key);
                return (v == null || v.isBlank()) ? defaultValue : v;
            }

            @Override
            public BigDecimal getDecimal(String key, BigDecimal defaultValue) {
                String v = store.get(key);
                if (v == null || v.isBlank()) return defaultValue;
                try {
                    return new BigDecimal(v);
                } catch (NumberFormatException ex) {
                    return defaultValue;
                }
            }
        };
        SysConfigMutationApi mutationApi = (key, name, val, group, remark) -> store.put(key, val);
        jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class))).thenReturn(1L);
        service = new SiteConfigService(queryApi, mutationApi, new ObjectMapper(), jdbcTemplate);
    }

    @Test
    void defaultsAreSafeWhenDbEmpty() {
        SiteConfigBundleVO bundle = service.getSiteConfigBundle();
        assertEquals("Game Next", bundle.brand().siteName());
        assertEquals("CNY", bundle.currency().code());
        assertEquals("¥", bundle.currency().symbol());
        assertEquals(2, bundle.currency().decimals());
        assertEquals("PREFIX", bundle.currency().position());
        assertEquals("black-gold", bundle.theme().preset());
        assertTrue(bundle.features().enableSafe());
        assertTrue(bundle.features().enableMall());
        assertFalse(bundle.features().requireInviteCode());
    }

    @Test
    void saveAndReloadClientBConfigAndManifest() {
        SiteConfigSaveReq req = new SiteConfigSaveReq();
        SiteConfigSaveReq.BrandReq brand = new SiteConfigSaveReq.BrandReq();
        brand.setSiteName("RoyalWin India");
        brand.setBrandTagline("Play & Win");
        brand.setSiteLogoUrl("/uploads/logo.png");
        brand.setPwaThemeColor("#059669");
        req.setBrand(brand);

        SiteConfigSaveReq.CurrencyReq currency = new SiteConfigSaveReq.CurrencyReq();
        currency.setCode("INR");
        currency.setSymbol("₹");
        currency.setDecimals(2);
        currency.setPosition("PREFIX");
        currency.setQuickRechargeAmounts(List.of(new BigDecimal("100"), new BigDecimal("500"), new BigDecimal("1000")));
        req.setCurrency(currency);

        SiteConfigSaveReq.ThemeReq theme = new SiteConfigSaveReq.ThemeReq();
        theme.setPreset("emerald-light");
        SiteConfigSaveReq.ThemeTokensReq tokens = new SiteConfigSaveReq.ThemeTokensReq();
        tokens.setPrimaryColor("#059669");
        tokens.setCardRadius(16);
        theme.setTokens(tokens);
        req.setTheme(theme);

        SiteConfigSaveReq.FeatureFlagsReq flags = new SiteConfigSaveReq.FeatureFlagsReq();
        flags.setEnableSafe(false);
        flags.setRequireInviteCode(true);
        flags.setRegisterMode("PHONE_ONLY");
        flags.setEnabledWithdrawTypes(List.of("UPI", "BANK_CARD"));
        req.setFeatures(flags);

        SiteConfigBundleVO saved = service.saveSiteConfigBundle(req);
        assertEquals("RoyalWin India", saved.brand().siteName());
        assertEquals("INR", saved.currency().code());
        assertEquals("₹", saved.currency().symbol());
        assertEquals("emerald-light", saved.theme().preset());
        assertEquals("#059669", saved.theme().tokens().primaryColor());
        assertEquals(16, saved.theme().tokens().cardRadius());
        assertFalse(saved.features().enableSafe());
        assertTrue(saved.features().enableMall());
        assertTrue(saved.features().requireInviteCode());
        assertEquals("PHONE_ONLY", saved.features().registerMode());

        Map<String, Object> manifest = service.buildWebManifest();
        assertEquals("RoyalWin India", manifest.get("name"));
        assertEquals("#059669", manifest.get("theme_color"));

        SiteSetupChecklistVO checklist = service.getSetupChecklist();
        assertEquals(6, checklist.totalCount());
        assertEquals(5, checklist.completedCount()); // ADMIN_2FA still false
    }

    @Test
    void rejectsUnsafeUrlAndInvalidThemeOrColor() {
        SiteConfigSaveReq badUrl = new SiteConfigSaveReq();
        SiteConfigSaveReq.BrandReq b1 = new SiteConfigSaveReq.BrandReq();
        b1.setSiteLogoUrl("javascript:alert(1)");
        badUrl.setBrand(b1);
        assertThrows(BizException.class, () -> service.saveSiteConfigBundle(badUrl));

        SiteConfigSaveReq protoRel = new SiteConfigSaveReq();
        SiteConfigSaveReq.BrandReq b2 = new SiteConfigSaveReq.BrandReq();
        b2.setSiteLogoUrl("//evil.example/a.png");
        protoRel.setBrand(b2);
        assertThrows(BizException.class, () -> service.saveSiteConfigBundle(protoRel));

        SiteConfigSaveReq backSlash = new SiteConfigSaveReq();
        SiteConfigSaveReq.BrandReq b2b = new SiteConfigSaveReq.BrandReq();
        b2b.setSiteLogoUrl("/\\evil.example/a.png");
        backSlash.setBrand(b2b);
        assertThrows(BizException.class, () -> service.saveSiteConfigBundle(backSlash));

        SiteConfigSaveReq badTheme = new SiteConfigSaveReq();
        SiteConfigSaveReq.ThemeReq t1 = new SiteConfigSaveReq.ThemeReq();
        t1.setPreset("neon-unknown");
        badTheme.setTheme(t1);
        assertThrows(BizException.class, () -> service.saveSiteConfigBundle(badTheme));

        SiteConfigSaveReq badColor = new SiteConfigSaveReq();
        SiteConfigSaveReq.BrandReq b3 = new SiteConfigSaveReq.BrandReq();
        b3.setPwaThemeColor("red");
        badColor.setBrand(b3);
        assertThrows(BizException.class, () -> service.saveSiteConfigBundle(badColor));

        SiteConfigSaveReq badTz = new SiteConfigSaveReq();
        SiteConfigSaveReq.LocaleReq l1 = new SiteConfigSaveReq.LocaleReq();
        l1.setTimezone("Mars/Olympus");
        badTz.setLocale(l1);
        assertThrows(BizException.class, () -> service.saveSiteConfigBundle(badTz));

        SiteConfigSaveReq badS3 = new SiteConfigSaveReq();
        SiteConfigSaveReq.StorageReq s1 = new SiteConfigSaveReq.StorageReq();
        s1.setProvider("S3");
        s1.setS3Endpoint("https://127.0.0.1:9000");
        badS3.setStorage(s1);
        assertThrows(BizException.class, () -> service.saveSiteConfigBundle(badS3));

        SiteConfigSaveReq httpS3 = new SiteConfigSaveReq();
        SiteConfigSaveReq.StorageReq s2 = new SiteConfigSaveReq.StorageReq();
        s2.setProvider("S3");
        s2.setS3Endpoint("http://93.184.216.34");
        httpS3.setStorage(s2);
        assertThrows(BizException.class, () -> service.saveSiteConfigBundle(httpS3));
    }

    @Test
    void masksStorageSecretAndKeepsOldSecretWhenBlankOrMasked() {
        SiteConfigSaveReq init = new SiteConfigSaveReq();
        SiteConfigSaveReq.StorageReq s = new SiteConfigSaveReq.StorageReq();
        s.setProvider("S3");
        s.setS3Endpoint("https://93.184.216.34");
        s.setS3Bucket("media-bucket");
        s.setS3AccessKey("AKIA123");
        s.setS3SecretKey("super-secret*9876");
        init.setStorage(s);

        SiteConfigBundleVO saved = service.saveSiteConfigBundle(init);
        assertTrue(saved.storage().hasSecretKey());
        assertEquals("****9876", saved.storage().s3SecretKeyMasked());

        // 原样回传掩码不应覆盖旧密钥（且含 * 的合法密钥已在上面成功写入！）
        SiteConfigSaveReq keep = new SiteConfigSaveReq();
        SiteConfigSaveReq.StorageReq s2 = new SiteConfigSaveReq.StorageReq();
        s2.setS3SecretKey("****9876");
        keep.setStorage(s2);
        service.saveSiteConfigBundle(keep);
        assertEquals("super-secret*9876", store.get("storage_s3_secret_key"));

        // 首页楼层排序规范化
        SiteConfigSaveReq layoutReq = new SiteConfigSaveReq();
        SiteConfigSaveReq.HomeSectionReq sec = new SiteConfigSaveReq.HomeSectionReq();
        sec.setKey("lottery");
        sec.setVisible(true);
        sec.setSortOrder(1);
        layoutReq.setHomeLayout(List.of(sec));
        SiteConfigBundleVO afterLayout = service.saveSiteConfigBundle(layoutReq);
        assertEquals("lottery", afterLayout.homeLayout().get(0).key());
        assertEquals(8, afterLayout.homeLayout().size());
    }

    @Test
    void validatesAndUpdatesUsdtExchangeRateAndLocaleWhitelist() {
        SiteConfigBundleVO defaults = service.getSiteConfigBundle();
        assertEquals(new BigDecimal("7.25"), defaults.currency().usdtExchangeRate());
        assertEquals("", defaults.currency().usdtRateUpdatedAt());

        // 越界
        SiteConfigSaveReq tooLow = new SiteConfigSaveReq();
        SiteConfigSaveReq.CurrencyReq c1 = new SiteConfigSaveReq.CurrencyReq();
        c1.setUsdtExchangeRate(new BigDecimal("0.00001"));
        tooLow.setCurrency(c1);
        assertThrows(BizException.class, () -> service.saveSiteConfigBundle(tooLow));

        SiteConfigSaveReq tooHigh = new SiteConfigSaveReq();
        SiteConfigSaveReq.CurrencyReq c2 = new SiteConfigSaveReq.CurrencyReq();
        c2.setUsdtExchangeRate(new BigDecimal("1000001"));
        tooHigh.setCurrency(c2);
        assertThrows(BizException.class, () -> service.saveSiteConfigBundle(tooHigh));

        // 超过 6 位小数
        SiteConfigSaveReq tooPrecise = new SiteConfigSaveReq();
        SiteConfigSaveReq.CurrencyReq c3 = new SiteConfigSaveReq.CurrencyReq();
        c3.setUsdtExchangeRate(new BigDecimal("7.1234567"));
        tooPrecise.setCurrency(c3);
        assertThrows(BizException.class, () -> service.saveSiteConfigBundle(tooPrecise));

        // 合法修改自动写入 UTC ISO-8601 时间戳
        SiteConfigSaveReq validRate = new SiteConfigSaveReq();
        SiteConfigSaveReq.CurrencyReq c4 = new SiteConfigSaveReq.CurrencyReq();
        c4.setUsdtExchangeRate(new BigDecimal("7.3456"));
        validRate.setCurrency(c4);
        SiteConfigBundleVO saved = service.saveSiteConfigBundle(validRate);
        assertEquals(new BigDecimal("7.3456"), saved.currency().usdtExchangeRate());
        assertTrue(saved.currency().usdtRateUpdatedAt().matches("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z$"));

        // 保存等值汇率不应刷新更新时间
        store.put("site_usdt_rate_updated_at", "2020-01-01T00:00:00Z");
        SiteConfigSaveReq sameRate = new SiteConfigSaveReq();
        SiteConfigSaveReq.CurrencyReq cSame = new SiteConfigSaveReq.CurrencyReq();
        cSame.setUsdtExchangeRate(new BigDecimal("7.34560"));
        sameRate.setCurrency(cSame);
        SiteConfigBundleVO afterSame = service.saveSiteConfigBundle(sameRate);
        assertEquals("2020-01-01T00:00:00Z", afterSame.currency().usdtRateUpdatedAt());

        // 语种白名单校验
        SiteConfigSaveReq badLang = new SiteConfigSaveReq();
        SiteConfigSaveReq.LocaleReq lBad = new SiteConfigSaveReq.LocaleReq();
        lBad.setEnabledLangs(List.of("zh-CN", "th-TH"));
        badLang.setLocale(lBad);
        assertThrows(BizException.class, () -> service.saveSiteConfigBundle(badLang));

        SiteConfigSaveReq okLang = new SiteConfigSaveReq();
        SiteConfigSaveReq.LocaleReq lOk = new SiteConfigSaveReq.LocaleReq();
        lOk.setEnabledLangs(List.of("zh-CN", "en-US", "pt-BR", "vi-VN", "hi-IN"));
        okLang.setLocale(lOk);
        assertEquals(5, service.saveSiteConfigBundle(okLang).locale().enabledLangs().size());
    }
}
