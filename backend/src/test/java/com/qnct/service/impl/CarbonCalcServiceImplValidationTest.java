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

    private CalcRequest request(String scope, BigDecimal quantity, BigDecimal factor) {
        return new CalcRequest("2026-10", new BigDecimal("10"), "t",
                List.of(new CalcItem("ENERGY", "电力（外购）", quantity, "万kWh", factor, scope)));
    }
}
