package com.qnct.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CarbonMathTest {

    @Test
    void cbamFactorUsesOfficialAnnualSchedule() {
        assertEquals(new BigDecimal("97.5"), CarbonMath.cbamFactor(2026));
        assertEquals(new BigDecimal("95.0"), CarbonMath.cbamFactor(2027));
        assertEquals(new BigDecimal("90.0"), CarbonMath.cbamFactor(2028));
        assertEquals(new BigDecimal("77.5"), CarbonMath.cbamFactor(2029));
        assertEquals(new BigDecimal("51.5"), CarbonMath.cbamFactor(2030));
        assertEquals(new BigDecimal("39.0"), CarbonMath.cbamFactor(2031));
        assertEquals(new BigDecimal("26.5"), CarbonMath.cbamFactor(2032));
        assertEquals(new BigDecimal("14.0"), CarbonMath.cbamFactor(2033));
        assertEquals(BigDecimal.ZERO, CarbonMath.cbamFactor(2034));
    }

    @Test
    void cbamCost2027MatchesOfficialFactor() {
        // 1000 tCO2e × (1 − 95%) × 87.27 = 4363.50 EUR
        BigDecimal cost = CarbonMath.cbamCost(new BigDecimal("1000"), 2027, new BigDecimal("87.27"));
        assertEquals(new BigDecimal("4363.50"), cost);
    }

    @Test
    void indirectScopeByCnCode() {
        assertFalse(CarbonMath.includeIndirect("7207"));
        assertFalse(CarbonMath.includeIndirect("7601"));
        assertTrue(CarbonMath.includeIndirect("2523"));
        assertTrue(CarbonMath.includeIndirect("3105"));
        assertTrue(CarbonMath.includeIndirect("2716"));
        assertTrue(CarbonMath.includeIndirect("2804"));
    }
}
