package com.qnct.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtUtilTest {

    private final JwtUtil jwt = new JwtUtil();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(jwt, "secret", "qnct-test-secret-key-0123456789abcdef");
        ReflectionTestUtils.setField(jwt, "expireMinutes", 120L);
    }

    @Test
    void revokedTokenBecomesInvalid() {
        String token = jwt.issue(1L, "user", Map.of("roleKey", "enterprise"));
        assertTrue(jwt.valid(token));
        jwt.revoke(token);
        assertFalse(jwt.valid(token));
        assertTrue(jwt.revoked(token));
    }

    @Test
    void malformedTokenIsInvalid() {
        assertFalse(jwt.valid("not-a-jwt"));
    }
}
