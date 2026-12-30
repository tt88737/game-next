package com.gamenext.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.SysConfigQueryApi;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class SiteFeatureGuardInterceptorTest {

    private SiteFeatureGuardInterceptor createWithJson(String json) {
        SysConfigQueryApi api = new SysConfigQueryApi() {
            @Override
            public String getString(String configKey, String defaultValue) {
                return "site_feature_flags_json".equals(configKey) ? json : defaultValue;
            }

            @Override
            public BigDecimal getDecimal(String configKey, BigDecimal defaultValue) {
                return defaultValue;
            }
        };
        return new SiteFeatureGuardInterceptor(api, new ObjectMapper());
    }

    @Test
    void blocksDisabledModulesWith403Json() throws Exception {
        SiteFeatureGuardInterceptor interceptor = createWithJson(
                "{\"enableSafe\":false,\"enableMall\":false,\"enableLottery\":true}"
        );

        MockHttpServletRequest safeReq = new MockHttpServletRequest("GET", "/api/v1/h5/safe/info");
        MockHttpServletResponse safeResp = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(safeReq, safeResp, new Object()));
        assertEquals(403, safeResp.getStatus());
        assertTrue(safeResp.getContentAsString().contains("40300"));

        MockHttpServletRequest mallReq = new MockHttpServletRequest("GET", "/api/v1/h5/mall/products");
        MockHttpServletResponse mallResp = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(mallReq, mallResp, new Object()));
        assertEquals(403, mallResp.getStatus());

        MockHttpServletRequest lotteryReq = new MockHttpServletRequest("GET", "/api/v1/h5/game/lottery/current");
        MockHttpServletResponse lotteryResp = new MockHttpServletResponse();
        assertTrue(interceptor.preHandle(lotteryReq, lotteryResp, new Object()));
    }

    @Test
    void allowsPublicAndUnmappedEndpoints() throws Exception {
        SiteFeatureGuardInterceptor interceptor = createWithJson(
                "{\"enableSafe\":false,\"enableMall\":false,\"enableLottery\":false,\"enableThirdGames\":false,\"enableChampionship\":false}"
        );
        MockHttpServletRequest publicReq = new MockHttpServletRequest("GET", "/api/v1/h5/public/config");
        MockHttpServletResponse publicResp = new MockHttpServletResponse();
        assertTrue(interceptor.preHandle(publicReq, publicResp, new Object()));
    }

    @Test
    void blocksNormalizedBypassAttemptsAndMalformedJsonFailClosed() throws Exception {
        SiteFeatureGuardInterceptor interceptor = createWithJson("{\"enableSafe\":false}");

        MockHttpServletRequest doubleSlash = new MockHttpServletRequest("GET", "//api//v1/h5/safe/info");
        MockHttpServletResponse r1 = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(doubleSlash, r1, new Object()));
        assertEquals(403, r1.getStatus());

        MockHttpServletRequest matrixReq = new MockHttpServletRequest("GET", "/api/v1/h5/safe;v=1/info");
        MockHttpServletResponse r2 = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(matrixReq, r2, new Object()));
        assertEquals(403, r2.getStatus());

        SiteFeatureGuardInterceptor broken = createWithJson("{broken-json");
        MockHttpServletRequest safeReq = new MockHttpServletRequest("GET", "/api/v1/h5/safe/info");
        MockHttpServletResponse r3 = new MockHttpServletResponse();
        assertFalse(broken.preHandle(safeReq, r3, new Object()));
        assertEquals(403, r3.getStatus());
    }
}
