package com.qnct.controller.gov;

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

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GovPassportControllerTest {

    private static final long USER_ID = 2L;
    private static final String APPLICATION_NO = "SQ-2026-5661";

    @Mock
    private JdbcTemplate jdbc;

    private GovPassportController controller;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(USER_ID, "gov", "李处长", "gov",
                1L, "贵州省生态环境厅", "ROLE_GOV", "ALL");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        controller = new GovPassportController(jdbc);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void passMovesApplicationToAgencyAndCreatesClaimableTask() {
        when(jdbc.queryForList(contains("FROM passport_application pa"), eq(APPLICATION_NO)))
                .thenReturn(List.of(Map.of(
                        "id", 5661L,
                        "application_no", APPLICATION_NO,
                        "org_id", 1001L,
                        "product_id", 2002L,
                        "product_name", "精煤（洗选产品）",
                        "standard", "ISO 14067",
                        "status", "PENDING_GOV",
                        "data_package_id", 5401L)));
        when(jdbc.update(contains("UPDATE passport_application"), eq("PENDING_AGENCY"),
                eq(USER_ID), eq("材料齐全"), eq(5661L))).thenReturn(1);

        Result<Map<String, Object>> result = controller.decide(
                APPLICATION_NO, Map.of("decision", "PASS", "comment", "材料齐全"));

        assertEquals(0, result.getCode());
        assertEquals("PENDING_AGENCY", result.getData().get("status"));
        assertEquals("AR-" + APPLICATION_NO, result.getData().get("reviewNo"));
        verify(jdbc).update(contains("INSERT INTO agency_review"),
                eq("AR-" + APPLICATION_NO), eq(5661L), eq(5401L), eq("ISO 14067"),
                anyString(), eq("AR-" + APPLICATION_NO));
    }

    @Test
    void rejectMovesApplicationToGovRejectedWithoutTask() {
        when(jdbc.queryForList(contains("FROM passport_application pa"), eq(APPLICATION_NO)))
                .thenReturn(List.of(Map.of(
                        "id", 5661L,
                        "application_no", APPLICATION_NO,
                        "org_id", 1001L,
                        "product_id", 2002L,
                        "product_name", "精煤（洗选产品）",
                        "standard", "ISO 14067",
                        "status", "PENDING_GOV",
                        "data_package_id", 5401L)));
        when(jdbc.update(contains("UPDATE passport_application"), eq("GOV_REJECTED"),
                eq(USER_ID), eq("材料不齐"), eq(5661L))).thenReturn(1);

        Result<Map<String, Object>> result = controller.decide(
                APPLICATION_NO, Map.of("decision", "REJECT", "comment", "材料不齐"));

        assertEquals(0, result.getCode());
        assertEquals("GOV_REJECTED", result.getData().get("status"));
        verify(jdbc, never()).update(contains("INSERT INTO agency_review"),
                any(), any(), any(), any(), any(), any());
    }

    @Test
    void rejectsApplicationNotInPendingGov() {
        when(jdbc.queryForList(contains("FROM passport_application pa"), eq(APPLICATION_NO)))
                .thenReturn(List.of(Map.of(
                        "id", 5661L,
                        "application_no", APPLICATION_NO,
                        "org_id", 1001L,
                        "product_id", 2002L,
                        "product_name", "精煤（洗选产品）",
                        "standard", "ISO 14067",
                        "status", "PENDING_AGENCY",
                        "data_package_id", 5401L)));

        BizException e = assertThrows(BizException.class, () -> controller.decide(
                APPLICATION_NO, Map.of("decision", "PASS", "comment", "同意")));

        assertEquals(409, e.getCode());
        verify(jdbc, never()).update(contains("UPDATE passport_application"),
                any(), any(), any(), any());
    }

    @Test
    void rejectsUnknownApplication() {
        when(jdbc.queryForList(contains("FROM passport_application pa"), eq(APPLICATION_NO)))
                .thenReturn(List.of());

        BizException e = assertThrows(BizException.class, () -> controller.decide(
                APPLICATION_NO, Map.of("decision", "PASS", "comment", "同意")));

        assertEquals(404, e.getCode());
    }
}
