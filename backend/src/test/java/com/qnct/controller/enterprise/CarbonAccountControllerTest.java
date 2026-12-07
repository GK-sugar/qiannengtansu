package com.qnct.controller.enterprise;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.security.LoginUser;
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
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CarbonAccountControllerTest {

    private static final long ORG_ID = 1001L;
    private static final long USER_ID = 4L;

    @Mock
    private JdbcTemplate jdbc;

    private CarbonAccountController controller;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(USER_ID, "enterprise", "王矿长", "enterprise",
                ORG_ID, "贵州黔能矿业", "ROLE_ENTERPRISE", "ORG");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        controller = new CarbonAccountController(jdbc);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void rejectsNegativeQuota() {
        BizException error = assertThrows(BizException.class, () -> controller.save(
                Map.of("year", 2026, "quota", -1, "ccerOffset", 0)));

        assertEquals(400, error.getCode());
        verify(jdbc, never()).update(any(String.class), any(Object[].class));
    }

    @Test
    void rejectsNegativeCcerOffset() {
        BizException error = assertThrows(BizException.class, () -> controller.save(
                Map.of("year", 2026, "quota", 100, "ccerOffset", -5)));

        assertEquals(400, error.getCode());
        verify(jdbc, never()).update(any(String.class), any(Object[].class));
    }

    @Test
    void rejectsMissingNumericFields() {
        BizException error = assertThrows(BizException.class, () -> controller.save(
                Map.of("year", 2026, "quota", 100)));

        assertEquals(400, error.getCode());
        verify(jdbc, never()).update(any(String.class), any(Object[].class));
    }

    @Test
    void validQuotaAndCcerStillSave() {
        when(jdbc.queryForObject(contains("SUM(emission_co2e)"), eq(BigDecimal.class),
                eq(ORG_ID), eq("2026%"))).thenReturn(new BigDecimal("1000000"));
        when(jdbc.update(contains("INSERT INTO ent_carbon_account"), any(Object[].class))).thenReturn(1);

        Result<Map<String, Object>> result = controller.save(
                Map.of("year", 2026, "quota", 500, "ccerOffset", 10));

        assertEquals(0, result.getCode());
        assertEquals(true, result.getData().get("saved"));
        assertEquals(false, result.getData().get("ccerCapped"));
        verify(jdbc).update(contains("INSERT INTO ent_carbon_account"), any(Object[].class));
    }
}
