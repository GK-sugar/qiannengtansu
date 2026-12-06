package com.qnct.task;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OpsScheduledTaskDeadlineTest {

    @Test
    void annualDeadlineRollsToNextYearAfterPassing() {
        assertEquals(LocalDate.of(2027, 3, 31),
                OpsScheduledTask.resolveDeadlineValue("03-31", "ANNUAL", LocalDate.of(2026, 12, 6)));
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
