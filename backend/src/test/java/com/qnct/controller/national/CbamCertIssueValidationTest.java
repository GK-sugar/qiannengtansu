package com.qnct.controller.national;

import com.qnct.common.Result;
import com.qnct.entity.CbamCertificate;
import com.qnct.mapper.CbamCertificateMapper;
import com.qnct.security.LoginUser;
import com.qnct.service.FileService;
import com.qnct.service.HashChainService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CbamCertIssueValidationTest {

    private static final long USER_ID = 1L;

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private CbamCertificateMapper mapper;
    @Mock
    private FileService files;
    @Mock
    private HashChainService hashChain;

    private CbamCertController controller;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(USER_ID, "national", "周司长", "national",
                9L, "国家应对气候变化战略中心", "ROLE_NATIONAL", "ALL");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        controller = new CbamCertController(jdbc, mapper, files, hashChain);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void issueRejectsMissingReportId() {
        Result<Map<String, Object>> result = controller.issue(Map.of());

        assertEquals(400, result.getCode());
        verify(mapper, never()).insert(any(CbamCertificate.class));
    }

    @Test
    void issueRejectsMissingReport() {
        when(jdbc.queryForList(contains("FROM cbam_verification_report WHERE id=?"), eq(1L)))
                .thenReturn(List.of());

        Result<Map<String, Object>> result = controller.issue(Map.of("reportId", 1L));

        assertEquals(404, result.getCode());
        verify(mapper, never()).insert(any(CbamCertificate.class));
    }

    @Test
    void issueRejectsFailedReport() {
        when(jdbc.queryForList(contains("FROM cbam_verification_report WHERE id=?"), eq(1L)))
                .thenReturn(List.of(Map.of("conclusion", "FAIL", "org_id", 1001L, "period_year", 2026)));

        Result<Map<String, Object>> result = controller.issue(Map.of("reportId", 1L));

        assertEquals(409, result.getCode());
        verify(mapper, never()).insert(any(CbamCertificate.class));
    }

    @Test
    void issueRejectsAlreadyIssuedReport() {
        when(jdbc.queryForList(contains("FROM cbam_verification_report WHERE id=?"), eq(1L)))
                .thenReturn(List.of(Map.of("conclusion", "PASS", "org_id", 1001L, "period_year", 2026)));
        when(jdbc.queryForObject(contains("COUNT(*) FROM cbam_certificate WHERE report_id"),
                eq(Long.class), eq(1L))).thenReturn(1L);

        Result<Map<String, Object>> result = controller.issue(Map.of("reportId", 1L));

        assertEquals(409, result.getCode());
        verify(mapper, never()).insert(any(CbamCertificate.class));
    }

    /**
     * ISSUE-28 回归：唯一键兜底时返回 409 业务错误，而不是 500。
     */
    @Test
    void issueReturns409WhenCertNoStillConflicts() {
        when(jdbc.queryForList(contains("FROM cbam_verification_report WHERE id=?"), eq(1L)))
                .thenReturn(List.of(Map.of("conclusion", "PASS", "org_id", 1001L, "period_year", 2026)));
        when(jdbc.queryForObject(contains("COUNT(*) FROM cbam_certificate WHERE report_id"),
                eq(Long.class), eq(1L))).thenReturn(0L);
        when(jdbc.queryForObject(contains("SELECT id FROM sys_org"), eq(Long.class), eq(1001L)))
                .thenReturn(1001L);
        when(jdbc.queryForObject(contains("FROM cbam_cert_sequence"), eq(Long.class), eq("2026-001001")))
                .thenReturn(3L);
        when(mapper.insert(any(CbamCertificate.class)))
                .thenThrow(new org.springframework.dao.DuplicateKeyException("uk_cert_no"));

        com.qnct.common.BizException error = org.junit.jupiter.api.Assertions.assertThrows(
                com.qnct.common.BizException.class, () -> controller.issue(Map.of("reportId", 1L)));

        assertEquals(409, error.getCode());
    }
}
