package com.qnct.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ISSUE-51 回归：字典全量接口必须要求登录，不能继续放在 permitAll 中。
 */
class SecurityConfigDictAccessTest {

    @Test
    void dictAllItemsRequiresAuthentication() throws Exception {
        String source = Files.readString(Path.of("src/main/java/com/qnct/config/SecurityConfig.java"));

        assertTrue(source.contains(".requestMatchers(\"/api/v1/admin/dict/allItems\").authenticated()"));
        int permitStart = source.indexOf(".requestMatchers(");
        int permitEnd = source.indexOf(").permitAll()", permitStart);
        assertTrue(permitStart >= 0 && permitEnd > permitStart);
        assertFalse(source.substring(permitStart, permitEnd).contains("/api/v1/admin/dict/allItems"));
    }
}
