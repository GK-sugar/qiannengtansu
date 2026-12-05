package com.qnct.controller.agency;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.security.LoginUser;
import com.qnct.service.LlmGateway;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AgencyReviewControllerTest {

    private static final long AGENCY_ID = 2L;
    private static final long USER_ID = 3L;
    private static final long APP_ID = 5661L;
    private static final long REVIEW_ID = 77L;
    private static final String REVIEW_NO = "AR-SQ-2026-5661";

    @Mock
    private LlmGateway llm;
    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private ObjectMapper objectMapper;

    private AgencyReviewController controller;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(USER_ID, "agency", "陈主任", "agency",
                AGENCY_ID, "中环低碳国际核查中心", "ROLE_AGENCY", "SELF");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        controller = new AgencyReviewController(llm, jdbc, objectMapper);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void passClaimsTaskAndCreatesNationalQueueInTonnes() {
        when(jdbc.queryForList(contains("FROM agency_review ar"), eq(REVIEW_NO), eq(AGENCY_ID)))
                .thenReturn(List.of(taskRow("PENDING")));
        when(jdbc.queryForList(contains("FROM carbon_report"), eq(1001L), eq(2002L)))
                .thenReturn(List.of(Map.of(
                        "id", 5302L,
                        "period", "2026-10",
                        "total_co2e", new BigDecimal("12150000"),
                        "intensity", new BigDecimal("186.9231"))));
        doReturn(1).when(jdbc).update(contains("INSERT INTO nat_final_issue"), any(), any(), any(), any());

        Result<Map<String, Object>> result = controller.decide(
                REVIEW_NO, Map.of("decision", "PASS", "comment", "复核通过"));

        assertEquals(0, result.getCode());
        assertEquals("PENDING_NATIONAL", result.getData().get("applicationStatus"));
        assertEquals(true, result.getData().get("natIssueCreated"));
        verify(jdbc).update(contains("UPDATE agency_review SET agency_id=?"), eq(AGENCY_ID), eq(REVIEW_ID));
        verify(jdbc).update(contains("UPDATE passport_application SET status=?"),
                eq("PENDING_NATIONAL"), eq(APP_ID));
        verify(jdbc).update(contains("INSERT INTO nat_final_issue"),
                eq("2026-10"),
                argThat(v -> new BigDecimal(v.toString()).compareTo(new BigDecimal("12150")) == 0),
                argThat(v -> new BigDecimal(v.toString()).compareTo(new BigDecimal("0.186923")) == 0),
                eq(APP_ID));
    }

    @Test
    void passRejectsWhenNoPublishedReport() {
        when(jdbc.queryForList(contains("FROM agency_review ar"), eq(REVIEW_NO), eq(AGENCY_ID)))
                .thenReturn(List.of(taskRow("PENDING")));
        when(jdbc.queryForList(contains("FROM carbon_report"), eq(1001L), eq(2002L)))
                .thenReturn(List.of());

        BizException e = assertThrows(BizException.class, () -> controller.decide(
                REVIEW_NO, Map.of("decision", "PASS", "comment", "复核通过")));

        assertEquals(409, e.getCode());
        verify(jdbc, never()).update(contains("UPDATE agency_review SET agency_id=?"), any(), any());
        verify(jdbc, never()).update(contains("INSERT INTO nat_final_issue"),
                any(), any(), any(), any());
    }

    @Test
    void rejectMovesApplicationToAgencyRejected() {
        when(jdbc.queryForList(contains("FROM agency_review ar"), eq(REVIEW_NO), eq(AGENCY_ID)))
                .thenReturn(List.of(taskRow("PENDING")));

        Result<Map<String, Object>> result = controller.decide(
                REVIEW_NO, Map.of("decision", "REJECT", "comment", "数据不完整"));

        assertEquals(0, result.getCode());
        assertEquals("AGENCY_REJECTED", result.getData().get("applicationStatus"));
        assertEquals(false, result.getData().get("natIssueCreated"));
        verify(jdbc).update(contains("UPDATE passport_application SET status=?"),
                eq("AGENCY_REJECTED"), eq(APP_ID));
        verify(jdbc, never()).update(contains("INSERT INTO nat_final_issue"),
                any(), any(), any(), any());
    }

    @Test
    void rejectsAlreadyDoneTask() {
        when(jdbc.queryForList(contains("FROM agency_review ar"), eq(REVIEW_NO), eq(AGENCY_ID)))
                .thenReturn(List.of(taskRow("DONE")));

        BizException e = assertThrows(BizException.class, () -> controller.decide(
                REVIEW_NO, Map.of("decision", "PASS", "comment", "重复")));

        assertEquals(409, e.getCode());
    }

    private Map<String, Object> taskRow(String status) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", REVIEW_ID);
        row.put("application_id", APP_ID);
        row.put("status", status);
        row.put("agency_id", null);
        row.put("application_no", "SQ-2026-5661");
        row.put("org_id", 1001L);
        row.put("product_id", 2002L);
        row.put("product_name", "精煤（洗选产品）");
        row.put("application_status", "PENDING_AGENCY");
        row.put("standard", "ISO 14067");
        return row;
    }
}
