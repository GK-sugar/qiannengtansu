package com.qnct.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ISSUE-36 回归：Actuator/Prometheus 内网白名单、CSP 去 unsafe-eval、静态资源安全头。
 */
class DeploySecurityConfigTest {

    @Test
    void composeHeaderDoesNotAdvertiseUnpublishedBackendPort() throws Exception {
        String compose = Files.readString(Path.of("../deploy/docker-compose.yml"));

        assertFalse(compose.contains("localhost:8082"));
        assertTrue(compose.contains("/actuator/health"));
        assertTrue(compose.contains("expose:"));
    }

    @Test
    void prometheusIsNotOpenToPublicAndSpringAllowsInternalScrape() throws Exception {
        String security = Files.readString(Path.of("src/main/java/com/qnct/config/SecurityConfig.java"));
        assertTrue(security.contains(".requestMatchers(\"/actuator/prometheus\").permitAll()"));

        for (String file : new String[]{"../deploy/nginx.conf", "../deploy/nginx.ssl.conf"}) {
            String nginx = Files.readString(Path.of(file));
            assertTrue(nginx.contains("location = /actuator/prometheus"));
            assertTrue(nginx.contains("allow 172.16.0.0/12"));
            assertTrue(nginx.contains("deny all;"));
            assertFalse(nginx.contains("unsafe-eval"));
            assertTrue(nginx.contains("Referrer-Policy"));
            assertTrue(nginx.contains("Content-Security-Policy"));
        }
    }
}
