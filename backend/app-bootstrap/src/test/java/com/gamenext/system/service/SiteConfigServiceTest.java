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
    }
}
