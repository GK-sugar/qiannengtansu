package com.qnct.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecretStrengthStartupGuardTest {

    @Test
    void rejectsTemplatePlaceholders() {
        SecretStrengthStartupGuard guard = new SecretStrengthStartupGuard(
                "please-change-me-to-a-long-random-string-minimum-32-chars",
                "change-this-hash-salt",
                "change-this-app-password",
                "change-this-redis-password");

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> guard.run(null));

        assertTrue(error.getMessage().contains("JWT_SECRET"));
        assertTrue(error.getMessage().contains("HASH_SALT"));
    }

    @Test
    void rejectsShortSecrets() {
        SecretStrengthStartupGuard guard = new SecretStrengthStartupGuard(
                "short-jwt", "short-salt", "short-db", "short-redis");

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> guard.run(null));

        assertTrue(error.getMessage().contains("长度"));
    }

    @Test
    void acceptsStrongSecrets() {
        SecretStrengthStartupGuard guard = new SecretStrengthStartupGuard(
                "a".repeat(64), "b".repeat(32), "c".repeat(24), "d".repeat(24));

        assertDoesNotThrow(() -> guard.run(null));
    }
}
