package com.qnct.service.impl;

import com.qnct.common.BizException;
import com.qnct.dto.CalcItem;
import com.qnct.dto.CalcRequest;
import com.qnct.dto.CalcResultDto;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CarbonCalcServiceImplValidationTest {

    private final CarbonCalcServiceImpl service = new CarbonCalcServiceImpl();

    @Test
    void rejectsNegativeQuantity() {
        CalcRequest request = request(null, new BigDecimal("-100"), BigDecimal.ONE);
        BizException error = assertThrows(BizException.class, () -> service.calc(request));
        assertEquals(400, error.getCode());
    }

    @Test
    void rejectsNullQuantity() {
        CalcRequest request = request(null, null, BigDecimal.ONE);
        BizException error = assertThrows(BizException.class, () -> service.calc(request));
        assertEquals(400, error.getCode());
    }

    @Test
    void rejectsNegativeFactor() {
        CalcRequest request = request(null, BigDecimal.ONE, new BigDecimal("-5"));
        BizException error = assertThrows(BizException.class, () -> service.calc(request));
        assertEquals(400, error.getCode());
    }

    @Test
    void normalValuesStillCalculate() {
        CalcResultDto result = service.calc(request("2", new BigDecimal("5"), new BigDecimal("2")));

        assertEquals(0, new BigDecimal("10").compareTo(result.getTotal()));
        assertEquals(0, new BigDecimal("1").compareTo(result.getIntensity()));
    }

    @Test
    void fuelCombustionUsesIpcFormula() {
        // 1 t × 30 GJ/t × 20 tC/TJ × 1 × 44/12 = 2200 kgCO2e
        CalcRequest request = new CalcRequest("2026-10", new BigDecimal("10"), "t",
                List.of(new CalcItem("ENERGY", "原煤", BigDecimal.ONE, "t", null, "1",
                        new BigDecimal("30"), new BigDecimal("20"), BigDecimal.ONE)));

        CalcResultDto result = service.calc(request);

        assertEquals(0, new BigDecimal("2200").compareTo(result.getTotal()));
        assertEquals(0, new BigDecimal("2200").compareTo(result.getScope1()));
        String formula = result.getItems().get(0).getFormula();
        assertTrue(formula.contains("NCV"));
        assertTrue(formula.contains("44/12"));
        assertEquals(0, new BigDecimal("2200").compareTo(result.getItems().get(0).getFactorValue()));
    }

    @Test
    void fuelCombustionRequiresAllThreeParameters() {
        CalcRequest request = new CalcRequest("2026-10", new BigDecimal("10"), "t",
                List.of(new CalcItem("ENERGY", "原煤", BigDecimal.ONE, "t", null, "1",
                        new BigDecimal("30"), null, BigDecimal.ONE)));

        BizException error = assertThrows(BizException.class, () -> service.calc(request));

        assertEquals(400, error.getCode());
    }

    @Test
    void rejectsOxidationRateAboveOne() {
        CalcRequest request = new CalcRequest("2026-10", new BigDecimal("10"), "t",
                List.of(new CalcItem("ENERGY", "原煤", BigDecimal.ONE, "t", null, "1",
                        new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("1.2"))));

        BizException error = assertThrows(BizException.class, () -> service.calc(request));

        assertEquals(400, error.getCode());
    }

    private CalcRequest request(String scope, BigDecimal quantity, BigDecimal factor) {
        return new CalcRequest("2026-10", new BigDecimal("10"), "t",
                List.of(new CalcItem("ENERGY", "电力（外购）", quantity, "万kWh", factor, scope)));
    }
}
