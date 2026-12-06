package com.qnct.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CarbonUnitTest {

    @Test
    void convertsKgToTonnes() {
        assertEquals(0, CarbonUnit.kgToT(new BigDecimal("3842750")).compareTo(new BigDecimal("3842.75")));
        assertEquals(0, CarbonUnit.kgToT(new BigDecimal("184.2")).compareTo(new BigDecimal("0.1842")));
        assertNull(CarbonUnit.kgToT(null));
    }

    @Test
    void convertsTonnesToKg() {
        assertEquals(0, CarbonUnit.tToKg(new BigDecimal("3842.75")).compareTo(new BigDecimal("3842750")));
        assertEquals(0, CarbonUnit.tToKg(new BigDecimal("0.1842")).compareTo(new BigDecimal("184.2")));
        assertNull(CarbonUnit.tToKg(null));
    }
}
