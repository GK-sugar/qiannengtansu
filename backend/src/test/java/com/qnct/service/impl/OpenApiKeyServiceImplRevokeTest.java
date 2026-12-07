package com.qnct.service.impl;

import com.qnct.common.BizException;
import com.qnct.mapper.SysApiKeyMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OpenApiKeyServiceImplRevokeTest {

    @Mock
    private SysApiKeyMapper mapper;
    @Mock
    private JdbcTemplate jdbc;

    @Test
    void revokeMissingKeyReturns404() {
        OpenApiKeyServiceImpl service = new OpenApiKeyServiceImpl(mapper, jdbc);
        when(jdbc.queryForList(contains("SELECT status FROM sys_api_key"), eq(7L))).thenReturn(List.of());

        BizException error = assertThrows(BizException.class, () -> service.revoke(7L, "安全事件"));

        assertEquals(404, error.getCode());
        verify(jdbc, never()).update(any(String.class), any(Object[].class));
    }

    @Test
    void revokeAlreadyDisabledIsIdempotent() {
        OpenApiKeyServiceImpl service = new OpenApiKeyServiceImpl(mapper, jdbc);
        when(jdbc.queryForList(contains("SELECT status FROM sys_api_key"), eq(7L)))
                .thenReturn(List.of(Map.of("status", "DISABLED")));

        assertTrue(service.revoke(7L, "再次吊销"));
        verify(jdbc, never()).update(any(String.class), any(Object[].class));
    }

    @Test
    void revokeActiveKeyDisablesIt() {
        OpenApiKeyServiceImpl service = new OpenApiKeyServiceImpl(mapper, jdbc);
        when(jdbc.queryForList(contains("SELECT status FROM sys_api_key"), eq(7L)))
                .thenReturn(List.of(Map.of("status", "ACTIVE")));
        when(jdbc.update(contains("UPDATE sys_api_key"), eq("安全事件"), eq(7L))).thenReturn(1);

        assertFalse(service.revoke(7L, "安全事件"));
        verify(jdbc).update(contains("status='DISABLED'"), eq("安全事件"), eq(7L));
    }
}
