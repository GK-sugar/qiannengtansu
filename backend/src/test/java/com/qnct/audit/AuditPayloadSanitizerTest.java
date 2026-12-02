package com.qnct.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuditPayloadSanitizerTest {

    private final AuditPayloadSanitizer sanitizer = new AuditPayloadSanitizer(new ObjectMapper(), 65536);

    @Test
    void masksSensitiveFieldsRecursively() {
        String json = sanitizer.toJson(Map.of(
                "username", "alice",
                "password", "secret-password",
                "nested", Map.of("accessToken", "token-value"),
                "items", List.of(Map.of("apiKey", "key-value"))));

        assertFalse(json.contains("secret-password"));
        assertFalse(json.contains("token-value"));
        assertFalse(json.contains("key-value"));
        assertTrue(json.contains("alice"));
        assertTrue(json.contains("***"));
    }

    @Test
    void masksSecretConfigValue() {
        String json = sanitizer.toJson(Map.of(
                "config_key", "sms.secret",
                "config_value", "super-secret",
                "is_secret", 1));

        assertFalse(json.contains("super-secret"));
        assertTrue(json.contains("sms.secret"));
    }

    @Test
    void truncatesLongValues() {
        AuditPayloadSanitizer small = new AuditPayloadSanitizer(new ObjectMapper(), 1024);
        String json = small.toJson(Map.of("content", "x".repeat(5000)));
        assertTrue(json.length() <= 1024);
    }
}
