package com.qnct.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.cors.CorsConfiguration;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ISSUE-19 回归：dev/local 即使 .env 只配 localhost，也必须放行 127.0.0.1:5175。
 */
class CorsConfigTest {

    @Test
    void devProfileAddsBothLocalFrontendOrigins() {
        CorsConfig config = new CorsConfig();
        ReflectionTestUtils.setField(config, "allowedOrigins", "http://localhost:5175");
        ReflectionTestUtils.setField(config, "activeProfiles", "dev,local");

        CorsConfiguration cfg = config.corsConfigurationSource()
                .getCorsConfiguration(new MockHttpServletRequest("OPTIONS", "/api/v1/auth/login"));

        List<String> origins = cfg.getAllowedOriginPatterns();
        assertTrue(origins.contains("http://localhost:5175"));
        assertTrue(origins.contains("http://127.0.0.1:5175"));
    }

    @Test
    void prodProfileDoesNotInjectLocalOrigins() {
        CorsConfig config = new CorsConfig();
        ReflectionTestUtils.setField(config, "allowedOrigins", "https://app.example.com");
        ReflectionTestUtils.setField(config, "activeProfiles", "prod");

        CorsConfiguration cfg = config.corsConfigurationSource()
                .getCorsConfiguration(new MockHttpServletRequest("OPTIONS", "/api/v1/auth/login"));

        List<String> origins = cfg.getAllowedOriginPatterns();
        assertTrue(origins.contains("https://app.example.com"));
        assertFalse(origins.contains("http://127.0.0.1:5175"));
    }
}
