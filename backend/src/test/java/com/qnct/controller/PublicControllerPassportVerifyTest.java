package com.qnct.controller;

import com.qnct.config.RateLimitStore;
import com.qnct.service.PassportService;
import com.qnct.service.impl.HashChainServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ISSUE-48 回归：公开护照验真必须写入 nat_mutual_scan，并按来源国/IP 去重。
 */
class PublicControllerPassportVerifyTest {

    private static final String TOKEN = "verify-token";
    private static final String PASSPORT_NO = "QN-PP-2026-0001";

    private final PassportService passportService = mock(PassportService.class);
    private final HashChainServiceImpl hashChain = mock(HashChainServiceImpl.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final PublicController controller =
            new PublicController(passportService, hashChain, jdbc, new RateLimitStore(null));

    @Test
    void verifiedPassportWritesMutualScanRecord() {
        when(passportService.verify(TOKEN)).thenReturn(Map.of(
                "status", "VERIFIED", "passport", Map.of("passportNo", PASSPORT_NO)));
        when(jdbc.update(contains("INSERT INTO sys_verify_log"), any(Object[].class))).thenReturn(1);
        when(jdbc.update(contains("INSERT INTO nat_mutual_scan"), any(Object[].class))).thenReturn(1);
        when(jdbc.queryForObject(contains("FROM nat_mutual_scan"), eq(Integer.class),
                eq(PASSPORT_NO), eq("127.0.0.1"), eq("DE"), eq("VERIFIED"))).thenReturn(0);
        MockHttpServletRequest request = request();

        controller.verify(TOKEN, request);

        verify(jdbc).update(contains("INSERT INTO nat_mutual_scan"),
                eq(PASSPORT_NO), eq("DE"), isNull(), eq("127.0.0.1"), eq("VERIFIED"), eq("N/A"));
    }

    @Test
    void duplicateScanWithinWindowIsNotInserted() {
        when(passportService.verify(TOKEN)).thenReturn(Map.of(
                "status", "VERIFIED", "passport", Map.of("passportNo", PASSPORT_NO)));
        when(jdbc.update(contains("INSERT INTO sys_verify_log"), any(Object[].class))).thenReturn(1);
        when(jdbc.queryForObject(contains("FROM nat_mutual_scan"), eq(Integer.class),
                eq(PASSPORT_NO), eq("127.0.0.1"), eq("DE"), eq("VERIFIED"))).thenReturn(1);

        controller.verify(TOKEN, request());

        verify(jdbc, never()).update(contains("INSERT INTO nat_mutual_scan"), any(Object[].class));
    }

    @Test
    void discrepancyPassportCreatesPendingScan() {
        when(passportService.verify(TOKEN)).thenReturn(Map.of(
                "status", "DISCREPANCY", "passport", Map.of("passportNo", PASSPORT_NO)));
        when(jdbc.update(contains("INSERT INTO sys_verify_log"), any(Object[].class))).thenReturn(1);
        when(jdbc.update(contains("INSERT INTO nat_mutual_scan"), any(Object[].class))).thenReturn(1);
        when(jdbc.queryForObject(contains("FROM nat_mutual_scan"), eq(Integer.class),
                eq(PASSPORT_NO), eq("127.0.0.1"), eq("DE"), eq("DISCREPANCY"))).thenReturn(0);
        MockHttpServletRequest request = request();

        controller.verify(TOKEN, request);

        verify(jdbc).update(contains("INSERT INTO nat_mutual_scan"),
                eq(PASSPORT_NO), eq("DE"), isNull(), eq("127.0.0.1"), eq("DISCREPANCY"), eq("PENDING"));
    }

    private MockHttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/public/verify/" + TOKEN);
        request.addHeader("CF-IPCountry", "DE");
        request.setRemoteAddr("127.0.0.1");
        return request;
    }
}
