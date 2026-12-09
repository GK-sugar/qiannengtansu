package com.qnct.task;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class OpsScheduledTaskDeadlineTest {

    @Test
    void annualDeadlineRollsToNextYearAfterPassing() {
        assertEquals(LocalDate.of(2027, 3, 31),
                OpsScheduledTask.resolveDeadlineValue("03-31", "ANNUAL", LocalDate.of(2026, 12, 6)));
    }

    @Test
    void oneOffDeadlineIsParsedAsFixedDate() {
        assertEquals(LocalDate.of(2026, 3, 31),
                OpsScheduledTask.resolveDeadlineValue("2026-03-31", "ANNUAL", LocalDate.of(2026, 1, 10)));
    }

    @Test
    void expiredOneOffDeadlineIsSkipped() {
        assertNull(OpsScheduledTask.resolveDeadlineValue("2026-03-31", "ANNUAL", LocalDate.of(2026, 12, 9)));
    }

    @Test
    void quarterlyDeadlineUsesQuarterEnd() {
        assertEquals(LocalDate.of(2026, 12, 31),
                OpsScheduledTask.resolveDeadlineValue("01-31", "QUARTERLY", LocalDate.of(2026, 12, 6)));
    }

    @Test
    void monthlyDeadlineUsesNextMonthDay() {
        assertEquals(LocalDate.of(2027, 1, 15),
                OpsScheduledTask.resolveDeadlineValue("01-15", "MONTHLY", LocalDate.of(2026, 12, 6)));
    }
}
