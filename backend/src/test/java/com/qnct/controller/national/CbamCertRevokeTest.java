package com.qnct.controller.national;

import com.qnct.common.Result;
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
class CbamCertRevokeTest {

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
    void revokeMissingCertificateReturns404() {
        when(jdbc.queryForList(contains("SELECT status, deleted FROM cbam_certificate"), eq(999L)))
                .thenReturn(List.of());

        Result<Map<String, Object>> result = controller.revoke(999L, Map.of("reason", "test"));

        assertEquals(404, result.getCode());
        verify(jdbc, never()).update(any(String.class), any(Object[].class));
    }

    @Test
    void revokeDeletedCertificateReturns404() {
        when(jdbc.queryForList(contains("SELECT status, deleted FROM cbam_certificate"), eq(7L)))
                .thenReturn(List.of(Map.of("status", "ISSUED", "deleted", 1)));

        Result<Map<String, Object>> result = controller.revoke(7L, Map.of("reason", "test"));

        assertEquals(404, result.getCode());
        verify(jdbc, never()).update(any(String.class), any(Object[].class));
    }

    @Test
    void revokeAlreadyRevokedIsIdempotent() {
        when(jdbc.queryForList(contains("SELECT status, deleted FROM cbam_certificate"), eq(7L)))
                .thenReturn(List.of(Map.of("status", "REVOKED", "deleted", 0)));

        Result<Map<String, Object>> result = controller.revoke(7L, Map.of("reason", "test"));

        assertEquals(0, result.getCode());
        assertEquals(true, result.getData().get("already"));
        verify(jdbc, never()).update(any(String.class), any(Object[].class));
    }

    @Test
    void revokeActiveCertificatePersists() {
        when(jdbc.queryForList(contains("SELECT status, deleted FROM cbam_certificate"), eq(7L)))
                .thenReturn(List.of(Map.of("status", "ISSUED", "deleted", 0)));
        when(jdbc.update(contains("UPDATE cbam_certificate"), eq(USER_ID), eq("test"), eq(7L))).thenReturn(1);

        Result<Map<String, Object>> result = controller.revoke(7L, Map.of("reason", "test"));

        assertEquals(0, result.getCode());
        assertEquals(false, result.getData().get("already"));
        verify(jdbc).update(contains("status='REVOKED'"), eq(USER_ID), eq("test"), eq(7L));
    }
}
