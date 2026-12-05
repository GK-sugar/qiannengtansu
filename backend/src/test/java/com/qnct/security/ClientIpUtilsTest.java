package com.qnct.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientIpUtilsTest {

    @AfterEach
    void reset() {
        ClientIpUtils.setTrustedProxies("");
    }

    @Test
    void ignoresForwardedHeaderFromUntrustedPeer() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("203.0.113.9");
        req.addHeader("X-Forwarded-For", "1.2.3.4");
        assertEquals("203.0.113.9", ClientIpUtils.resolve(req));
    }

    @Test
    void ignoresSpoofedXffFromLoopbackByDefault() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("127.0.0.1");
        req.addHeader("X-Forwarded-For", "1.2.3.4");
        assertEquals("127.0.0.1", ClientIpUtils.resolve(req));
    }

    @Test
    void honorsForwardedHeaderFromDockerProxy() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("172.18.0.5");
        req.addHeader("X-Forwarded-For", "198.51.100.7, 172.18.0.5");
        assertEquals("198.51.100.7", ClientIpUtils.resolve(req));
    }

    @Test
    void ignoresMalformedForwardedValue() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("172.18.0.5");
        req.addHeader("X-Forwarded-For", "not-an-ip");
        assertEquals("172.18.0.5", ClientIpUtils.resolve(req));
    }

    @Test
    void honorsExplicitConfiguredProxy() {
        ClientIpUtils.setTrustedProxies("203.0.113.10");
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("203.0.113.10");
        req.addHeader("X-Real-IP", "198.51.100.8");
        assertEquals("198.51.100.8", ClientIpUtils.resolve(req));
    }
}
