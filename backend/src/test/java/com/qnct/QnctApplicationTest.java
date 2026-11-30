package com.qnct;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class QnctApplicationTest {

    @Test
    void rejectsDemoWithConflictingCommandLineProfile() {
        assertThrows(IllegalStateException.class, () -> ReflectionTestUtils.invokeMethod(
                QnctApplication.class, "rejectConflictingProfiles",
                (Object) new String[] {"--spring.profiles.active=prod"}));
    }

    @Test
    void acceptsDemoWithMatchingCommandLineProfile() {
        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(
                QnctApplication.class, "rejectConflictingProfiles",
                (Object) new String[] {"--spring.profiles.active=demo"}));
    }
}
