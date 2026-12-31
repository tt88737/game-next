package com.gamenext.common.web;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientIpResolverTest {

    @Test
    void rejectsUntrustedRemoteAddrHeaders() {
        ClientIpResolver resolver = new ClientIpResolver("10.0.0.1");
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("203.0.113.5");
        req.addHeader("X-Real-IP", "198.51.100.1");
        req.addHeader("X-Forwarded-For", "198.51.100.2");
        assertEquals("203.0.113.5", resolver.resolve(req));
    }

    @Test
    void prefersValidXRealIpOverSpoofedXff() {
        ClientIpResolver resolver = new ClientIpResolver("");
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("127.0.0.1");
        req.addHeader("X-Real-IP", "198.51.100.88");
        req.addHeader("X-Forwarded-For", "1.2.3.4, 5.6.7.8");
        assertEquals("198.51.100.88", resolver.resolve(req));
    }

    @Test
    void parsesXffRightToLeftSkippingTrustedProxies() {
        ClientIpResolver resolver = new ClientIpResolver("10.0.0.1, 10.0.0.2");
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("127.0.0.1");
        // 客户端伪造最左段 1.2.3.4，真实 IP 为 198.51.100.77，经两层受信任代理转发
        req.addHeader("X-Forwarded-For", "1.2.3.4, 198.51.100.77, 10.0.0.2, 10.0.0.1");
        assertEquals("198.51.100.77", resolver.resolve(req));
    }

    @Test
    void ignoresInvalidXRealIpAndFallsBackToRightmostXff() {
        ClientIpResolver resolver = new ClientIpResolver("");
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("127.0.0.1");
        req.addHeader("X-Real-IP", "not-an-ip!");
        req.addHeader("X-Forwarded-For", "1.2.3.4, 198.51.100.99, unknown");
        assertEquals("198.51.100.99", resolver.resolve(req));
    }
}
