package com.qnct.controller.enterprise;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.entity.NatTariffRule;
import com.qnct.mapper.NatTariffRuleMapper;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CbamControllerValidationTest {

    private static final long ORG_ID = 1001L;
    private static final long USER_ID = 4L;

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private NatTariffRuleMapper tariffMapper;

    private CbamController controller;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(USER_ID, "enterprise", "王矿长", "enterprise",
                ORG_ID, "贵州黔能矿业", "ROLE_ENTERPRISE", "ORG");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        controller = new CbamController(jdbc, tariffMapper);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void rejectsNegativeInstallationCapacity() {
        BizException error = assertThrows(BizException.class,
                () -> controller.saveInstallation(Map.of("capacity", -1)));

        assertEquals(400, error.getCode());
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void rejectsOutOfRangeLatitude() {
        BizException error = assertThrows(BizException.class,
                () -> controller.saveInstallation(Map.of("latitude", 91)));

        assertEquals(400, error.getCode());
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void rejectsNegativeDeclarationEmission() {
        BizException error = assertThrows(BizException.class, () -> controller.declare(
                Map.of("exportQty", 10, "directEmission", -1, "indirectEmission", 0)));

        assertEquals(400, error.getCode());
        verify(jdbc, never()).update(contains("INSERT INTO ent_cbam_declaration"), any(Object[].class));
    }

    @Test
    void rejectsMissingDeclarationNumbers() {
        BizException error = assertThrows(BizException.class,
                () -> controller.declare(Map.of("exportQty", 10)));

        assertEquals(400, error.getCode());
        verify(jdbc, never()).update(contains("INSERT INTO ent_cbam_declaration"), any(Object[].class));
    }

    @Test
    void declarationRejectsForeignInstallation() {
        when(jdbc.queryForObject(contains("FROM ent_cbam_installation"), eq(Long.class),
                eq(9L), eq(ORG_ID))).thenReturn(0L);

        Result<Map<String, Object>> result = controller.declare(Map.of(
                "exportQty", 0, "directEmission", 0, "indirectEmission", 0, "installationId", 9));

        assertEquals(403, result.getCode());
        verify(jdbc, never()).update(contains("INSERT INTO ent_cbam_declaration"), any(Object[].class));
    }

    @Test
    void submitDraftMarksSubmitted() {
        when(jdbc.queryForList(contains("SELECT status FROM ent_cbam_declaration"), eq(5L), eq(ORG_ID)))
                .thenReturn(java.util.List.of(Map.of("status", "DRAFT")));
        when(jdbc.update(contains("SET status='SUBMITTED', submit_time=NOW()"), eq(5L), eq(ORG_ID)))
                .thenReturn(1);

        Result<Map<String, Object>> result = controller.submitDeclaration(5L);

        assertEquals(0, result.getCode());
        assertEquals("SUBMITTED", result.getData().get("status"));
        assertEquals(null, result.getData().get("already"));
        verify(jdbc).update(contains("AND status='DRAFT'"), eq(5L), eq(ORG_ID));
    }

    @Test
    void submitIsIdempotentWhenAlreadySubmitted() {
        when(jdbc.queryForList(contains("SELECT status FROM ent_cbam_declaration"), eq(5L), eq(ORG_ID)))
                .thenReturn(java.util.List.of(Map.of("status", "SUBMITTED")));

        Result<Map<String, Object>> result = controller.submitDeclaration(5L);

        assertEquals(0, result.getCode());
        assertEquals(true, result.getData().get("already"));
        verify(jdbc, never()).update(contains("SET status='SUBMITTED'"), any(Object[].class));
    }

    @Test
    void hydrogenIsNeverDeMinimisExempt() {
        stubEuaPrice();
        stubPriorExport(BigDecimal.ZERO);

        Result<Map<String, Object>> result = controller.declare(Map.of(
                "periodYear", 2026, "cnCode", "2844500000", "exportQty", 1,
                "directEmission", 100, "indirectEmission", 0));

        assertEquals(0, result.getCode());
        assertEquals(false, result.getData().get("exempt"));
        assertTrue(((BigDecimal) result.getData().get("certificateCost")).compareTo(BigDecimal.ZERO) > 0);
    }

    @Test
    void electricityIsNeverDeMinimisExempt() {
        stubEuaPrice();
        stubPriorExport(BigDecimal.ZERO);

        Result<Map<String, Object>> result = controller.declare(Map.of(
                "periodYear", 2026, "cnCode", "2716000000", "exportQty", 1,
                "directEmission", 100, "indirectEmission", 0));

        assertEquals(0, result.getCode());
        assertEquals(false, result.getData().get("exempt"));
    }

    @Test
    void steelUnderFiftyTonnesRemainsExempt() {
        stubEuaPrice();
        stubPriorExport(BigDecimal.ZERO);
        when(jdbc.queryForList(contains("SELECT industry FROM ref_cn_product"),
                eq(String.class), eq("7206900000"))).thenReturn(java.util.List.of("STEEL"));

        Result<Map<String, Object>> result = controller.declare(Map.of(
                "periodYear", 2026, "cnCode", "7206900000", "exportQty", 49,
                "directEmission", 100, "indirectEmission", 0));

        assertEquals(0, result.getCode());
        assertEquals(true, result.getData().get("exempt"));
        assertEquals(0, ((BigDecimal) result.getData().get("certificateCost")).compareTo(BigDecimal.ZERO));
    }

    private void stubEuaPrice() {
        NatTariffRule rule = new NatTariffRule();
        rule.setStatus("ACTIVE");
        rule.setTariffRate(new BigDecimal("87.27"));
        when(tariffMapper.selectList(any())).thenReturn(java.util.List.of(rule));
    }

    private void stubPriorExport(BigDecimal sum) {
        when(jdbc.queryForObject(contains("COALESCE(SUM(export_qty)"), eq(BigDecimal.class),
                eq(ORG_ID), eq(2026))).thenReturn(sum);
    }

    @Test
    void submitRejectsNonDraftDeclaration() {
        when(jdbc.queryForList(contains("SELECT status FROM ent_cbam_declaration"), eq(5L), eq(ORG_ID)))
                .thenReturn(java.util.List.of(Map.of("status", "ACCEPTED")));

        Result<Map<String, Object>> result = controller.submitDeclaration(5L);

        assertEquals(409, result.getCode());
        verify(jdbc, never()).update(contains("SET status='SUBMITTED'"), any(Object[].class));
    }
}
