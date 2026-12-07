package com.qnct.controller.enterprise;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.dto.CalcResultDto;
import com.qnct.security.LoginUser;
import com.qnct.service.CarbonCalcService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductFootprintControllerTest {

    private static final long ORG_ID = 1001L;
    private static final long USER_ID = 4L;

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private CarbonCalcService calcService;

    private ProductFootprintController controller;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(USER_ID, "enterprise", "王矿长", "enterprise",
                ORG_ID, "贵州黔能矿业", "ROLE_ENTERPRISE", "ORG");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        controller = new ProductFootprintController(jdbc, calcService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void rejectsNegativeInputQuantity() {
        BizException error = assertThrows(BizException.class, () -> controller.compute(
                body(new BigDecimal("100"), new BigDecimal("-1"), new BigDecimal("2"))));

        assertEquals(400, error.getCode());
        verify(calcService, never()).calc(any());
    }

    @Test
    void rejectsNegativeInputFactor() {
        BizException error = assertThrows(BizException.class, () -> controller.compute(
                body(new BigDecimal("100"), new BigDecimal("1"), new BigDecimal("-2"))));

        assertEquals(400, error.getCode());
        verify(calcService, never()).calc(any());
    }

    @Test
    void rejectsMissingOutput() {
        Map<String, Object> request = Map.of("items", List.of(
                Map.of("quantity", 1, "factorValue", 2, "unit", "t")));

        BizException error = assertThrows(BizException.class, () -> controller.compute(request));

        assertEquals(400, error.getCode());
    }

    @Test
    void validInputsStillPersistFootprint() {
        CalcResultDto dto = new CalcResultDto("2026-10",
                new BigDecimal("200"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("200"), new BigDecimal("2"), "kgCO2e/t", List.of());
        when(calcService.calc(any())).thenReturn(dto);
        when(jdbc.update(contains("INSERT INTO ent_product_footprint"), any(Object[].class))).thenReturn(1);

        Result<Map<String, Object>> result = controller.compute(
                body(new BigDecimal("100"), new BigDecimal("10"), new BigDecimal("20")));

        assertEquals(0, result.getCode());
        assertEquals(0, new BigDecimal("2").compareTo((BigDecimal) result.getData().get("perUnit")));
        verify(jdbc).update(contains("INSERT INTO ent_product_footprint"), any(Object[].class));
    }

    private Map<String, Object> body(BigDecimal output, BigDecimal quantity, BigDecimal factor) {
        return Map.of(
                "productName", "精煤",
                "period", "2026-10",
                "functionalUnit", "1 t",
                "output", output,
                "items", List.of(Map.of(
                        "activityType", "MATERIAL",
                        "activityName", "原煤",
                        "quantity", quantity,
                        "unit", "t",
                        "factorValue", factor,
                        "scope", "1")));
    }
}
