package com.qnct.controller.gov;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.common.Result;
import com.qnct.security.DataScopeContext;
import com.qnct.service.LlmGateway;
import com.qnct.service.ReviewScoringService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewControllerPaginationTest {

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private LlmGateway llm;
    @Mock
    private ReviewScoringService scoring;

    private ReviewController controller;

    @BeforeEach
    void setUp() {
        DataScopeContext.set(DataScopeContext.Scope.ALL, 1L, 1L, "admin", null);
        controller = new ReviewController(llm, jdbc, scoring, new ObjectMapper());
    }

    @AfterEach
    void tearDown() {
        DataScopeContext.clear();
    }

    @Test
    void tasksApplyServerSideFiltersAndReturnTotal() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(15L);
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of(Map.of("no", "T-001")));

        Result<List<Map<String, Object>>> result =
                controller.tasks(2, 10, "贵阳市", "flagged", "煤矿");

        assertEquals(0, result.getCode());
        assertEquals(15L, result.getTotal());
        assertEquals(1, result.getData().size());

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(sql.capture(), eq("贵阳市"), eq("%煤矿%"), eq("%煤矿%"), eq(10), eq(10));
        assertTrue(sql.getValue().contains("o.city = ?"));
        assertTrue(sql.getValue().contains("t.anomaly_count > 0"));
        assertTrue(sql.getValue().contains("LIMIT ? OFFSET ?"));
    }

    @Test
    void selfScopeOnlyListsTasksReviewedBySelf() {
        DataScopeContext.set(DataScopeContext.Scope.SELF, 11L, 77L, "gov", null);
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());

        controller.tasks(null, null, null, null, null);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(sql.capture(), eq(77L));
        assertTrue(sql.getValue().contains("t.reviewer_id = ?"),
                "SELF 账号的初审列表必须按经办人过滤");
    }
}
