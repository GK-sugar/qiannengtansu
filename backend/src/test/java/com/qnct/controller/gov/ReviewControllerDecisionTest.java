package com.qnct.controller.gov;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.security.DataScopeContext;
import com.qnct.security.LoginUser;
import com.qnct.service.LlmGateway;
import com.qnct.service.ReviewScoringService;
import com.qnct.service.RuleEngineService;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewControllerDecisionTest {

    private static final long USER_ID = 2L;
    private static final String TASK_NO = "GS-2026-0005";

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private LlmGateway llm;
    @Mock
    private ReviewScoringService scoring;

    private ReviewController controller;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(USER_ID, "gov", "李处长", "gov",
                1L, "贵州省生态环境厅", "ROLE_GOV", "ALL");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        DataScopeContext.set(DataScopeContext.Scope.ALL, 1L, USER_ID, "gov", null);
        controller = new ReviewController(llm, jdbc, scoring, new ObjectMapper());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        DataScopeContext.clear();
    }

    @Test
    void passPersistsReviewerTimeConclusionAndF6Result() {
        when(jdbc.queryForList(contains("FROM gov_review_task t"), eq(TASK_NO)))
                .thenReturn(List.of(task("PENDING")));
        when(scoring.score(1001L, 2002L, "2026-10"))
                .thenReturn(new ReviewScoringService.Result(
                        new BigDecimal("50.0"), List.of(anomaly()), null));
        when(jdbc.update(contains("UPDATE gov_review_task"), eq("PASS"), eq(USER_ID),
                eq("初审通过"), anyString(), eq(1), eq(5805L))).thenReturn(1);

        Result<Map<String, Object>> result = controller.pass(TASK_NO, Map.of("comment", "初审通过"));

        assertEquals(0, result.getCode());
        assertEquals("PASS", result.getData().get("status"));
        assertEquals(0, new BigDecimal("50.0").compareTo((BigDecimal) result.getData().get("score")));
        assertEquals(1, result.getData().get("anomalyCount"));
        verify(jdbc).update(contains("review_time=NOW()"), eq("PASS"), eq(USER_ID),
                eq("初审通过"), contains("电力（外购）"), eq(1), eq(5805L));
        verify(jdbc).update(contains("INSERT INTO gov_approval_letter"),
                anyString(), anyString(), eq(5805L));
    }

    @Test
    void duplicatePassIsIdempotent() {
        when(jdbc.queryForList(contains("FROM gov_review_task t"), eq(TASK_NO)))
                .thenReturn(List.of(task("PASS")));

        Result<Map<String, Object>> result = controller.pass(TASK_NO, Map.of("comment", "再次通过"));

        assertEquals(0, result.getCode());
        assertEquals("PASS", result.getData().get("status"));
        assertEquals(true, result.getData().get("already"));
        verify(jdbc, never()).update(anyString(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void rejectPersistsReviewAndPreservesStoredAnomaliesWhenF6Unavailable() {
        when(jdbc.queryForList(contains("FROM gov_review_task t"), eq(TASK_NO)))
                .thenReturn(List.of(task("PENDING")));
        when(scoring.score(1001L, 2002L, "2026-10"))
                .thenReturn(ReviewScoringService.Result.none("无历史基准期"));
        when(jdbc.update(contains("UPDATE gov_review_task"), eq("REJECT"), eq(USER_ID),
                eq("材料不齐"), any(), any(), eq(5805L))).thenReturn(1);

        Result<Map<String, Object>> result = controller.reject(TASK_NO, Map.of("comment", "材料不齐"));

        assertEquals(0, result.getCode());
        assertEquals("REJECT", result.getData().get("status"));
        assertNull(result.getData().get("score"));
        assertEquals("无历史基准期", result.getData().get("scoreNote"));
        assertNull(result.getData().get("anomalyCount"));
        verify(jdbc).update(contains("COALESCE(?, rule_hits)"), eq("REJECT"), eq(USER_ID),
                eq("材料不齐"), any(), any(), eq(5805L));
    }

    @Test
    void duplicateRejectIsIdempotent() {
        when(jdbc.queryForList(contains("FROM gov_review_task t"), eq(TASK_NO)))
                .thenReturn(List.of(task("REJECT")));

        Result<Map<String, Object>> result = controller.reject(TASK_NO, Map.of());

        assertEquals(0, result.getCode());
        assertEquals("REJECT", result.getData().get("status"));
        assertEquals(true, result.getData().get("already"));
        verify(jdbc, never()).update(anyString(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void rejectsPassWhenTaskAlreadyAutoPassed() {
        when(jdbc.queryForList(contains("FROM gov_review_task t"), eq(TASK_NO)))
                .thenReturn(List.of(task("AUTO_PASS")));

        BizException error = assertThrows(BizException.class,
                () -> controller.pass(TASK_NO, Map.of()));

        assertEquals(409, error.getCode());
        verify(jdbc, never()).update(anyString(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void rejectsCrossCityTask() {
        DataScopeContext.set(DataScopeContext.Scope.REGION, 1L, USER_ID, "gov", "贵阳市");
        when(jdbc.queryForList(contains("FROM gov_review_task t"), eq(TASK_NO), eq("贵阳市")))
                .thenReturn(List.of());

        BizException error = assertThrows(BizException.class,
                () -> controller.pass(TASK_NO, Map.of()));

        assertEquals(404, error.getCode());
    }

    @Test
    void reportsConflictWhenConcurrentUpdateLosesRace() {
        when(jdbc.queryForList(contains("FROM gov_review_task t"), eq(TASK_NO)))
                .thenReturn(List.of(task("ALERT")));
        when(scoring.score(1001L, 2002L, "2026-10"))
                .thenReturn(new ReviewScoringService.Result(new BigDecimal("100.0"), List.of(), null));
        when(jdbc.update(contains("UPDATE gov_review_task"), eq("PASS"), eq(USER_ID),
                eq("初审通过"), anyString(), eq(0), eq(5805L))).thenReturn(0);

        BizException error = assertThrows(BizException.class,
                () -> controller.pass(TASK_NO, Map.of()));

        assertEquals(409, error.getCode());
    }

    @Test
    void selfAccountCannotDecideTaskNotReviewedBySelf() {
        DataScopeContext.set(DataScopeContext.Scope.SELF, 11L, USER_ID, "gov", null);
        Map<String, Object> row = new java.util.HashMap<>(task("PENDING"));
        row.put("reviewerId", 99L);
        when(jdbc.queryForList(contains("FROM gov_review_task t"), eq(TASK_NO)))
                .thenReturn(List.of(row));

        BizException error = assertThrows(BizException.class,
                () -> controller.pass(TASK_NO, Map.of()));

        assertEquals(403, error.getCode());
        verify(jdbc, never()).update(anyString(), any(), any(), any(), any(), any(), any());
    }

    private Map<String, Object> task(String status) {
        return Map.of("id", 5805L, "task_no", TASK_NO, "dataType", "APPLICATION",
                "sourceOrgId", 1001L, "status", status, "period", "2026-10",
                "productId", 2002L, "city", "贵阳市");
    }

    private RuleEngineService.Anomaly anomaly() {
        return new RuleEngineService.Anomaly("电力（外购）", new BigDecimal("3411534.6"),
                new BigDecimal("4712959.2"), new BigDecimal("27.6"), "偏低",
                "电力（外购）环比波动 27.60%(偏低)，超过 ±20% 阈值");
    }
}
