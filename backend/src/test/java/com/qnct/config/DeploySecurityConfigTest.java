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
    void nginxUsesRealIpRateLimitsAndNoDeadFilesRoute() throws Exception {
        for (String file : new String[]{"../deploy/nginx.conf", "../deploy/nginx.ssl.conf"}) {
            String nginx = Files.readString(Path.of(file));
            assertTrue(nginx.contains("real_ip_header X-Forwarded-For"));
            assertTrue(nginx.contains("zone=open_api"));
            assertTrue(nginx.contains("zone=admin_api"));
            assertFalse(nginx.contains("location /files/"));
        }
    }

    @Test
    void containersRunNonRootWithReadOnlyRootAndDroppedCapabilities() throws Exception {
        String backend = Files.readString(Path.of("Dockerfile"));
        String frontend = Files.readString(Path.of("../frontend/Dockerfile"));
        String compose = Files.readString(Path.of("../deploy/docker-compose.yml"));

        assertTrue(backend.contains("USER 10001:10001"));
        assertTrue(frontend.contains("nginxinc/nginx-unprivileged"));
        assertTrue(frontend.contains("EXPOSE 8080"));
        assertTrue(compose.contains("read_only: true"));
        assertTrue(compose.contains("cap_drop:"));
        assertTrue(compose.contains("no-new-privileges:true"));
    }

    @Test
    void backendDirectCspMatchesNginxWithoutUnsafeEval() throws Exception {
        String security = Files.readString(Path.of("src/main/java/com/qnct/config/SecurityConfig.java"));

        assertFalse(security.contains("unsafe-eval"), "后端直连 CSP 不应包含 unsafe-eval");
        assertTrue(security.contains("https://webapi.amap.com"));
        assertTrue(security.contains("script-src 'self' https://webapi.amap.com"));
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
