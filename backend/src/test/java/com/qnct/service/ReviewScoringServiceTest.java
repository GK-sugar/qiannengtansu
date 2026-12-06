package com.qnct.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewScoringServiceTest {

    @Mock
    private JdbcTemplate jdbc;

    private ReviewScoringService service() {
        return new ReviewScoringService(jdbc, new RuleEngineService());
    }

    @Test
    void scoresByRatioOfIndicatorsWithinThreshold() {
        ReviewScoringService service = service();
        when(jdbc.queryForList(contains("SELECT MAX(period)"), eq(String.class), eq(1001L), eq("2026-10")))
                .thenReturn(List.of("2026-09"));
        when(jdbc.queryForList(contains("GROUP BY activity_name"), eq(1001L), eq("2026-10")))
                .thenReturn(List.of(
                        Map.of("name", "电力（外购）", "total", new BigDecimal("3411534.6")),
                        Map.of("name", "原煤", "total", new BigDecimal("2471365"))));
        when(jdbc.queryForList(contains("GROUP BY activity_name"), eq(1001L), eq("2026-09")))
                .thenReturn(List.of(
                        Map.of("name", "电力（外购）", "total", new BigDecimal("4712959.2")),
                        Map.of("name", "原煤", "total", new BigDecimal("2400920"))));

        ReviewScoringService.Result result = service.score(1001L, null, "2026-10");

        assertNotNull(result.score());
        assertEquals(0, new BigDecimal("50.0").compareTo(result.score()));
        assertEquals(1, result.anomalies().size());
        assertTrue(result.anomalies().get(0).getDesc().contains("电力（外购）"));
        assertNull(result.note());
    }

    @Test
    void scopesIndicatorsToProductWhenProvided() {
        ReviewScoringService service = service();
        when(jdbc.queryForList(contains("SELECT MAX(period)"), eq(String.class),
                eq(1001L), eq(2002L), eq("2026-10"))).thenReturn(List.of("2026-09"));
        when(jdbc.queryForList(contains("GROUP BY activity_name"),
                eq(1001L), eq("2026-10"), eq(2002L)))
                .thenReturn(List.of(Map.of("name", "原煤", "total", new BigDecimal("100"))));
        when(jdbc.queryForList(contains("GROUP BY activity_name"),
                eq(1001L), eq("2026-09"), eq(2002L)))
                .thenReturn(List.of(Map.of("name", "原煤", "total", new BigDecimal("90"))));

        ReviewScoringService.Result result = service.score(1001L, 2002L, "2026-10");

        assertEquals(0, new BigDecimal("100.0").compareTo(result.score()));
        assertTrue(result.anomalies().isEmpty());
        verify(jdbc).queryForList(contains("AND product_id=?"), eq(1001L), eq("2026-10"), eq(2002L));
    }

    @Test
    void reportsNoHistoryWhenNoBasePeriod() {
        ReviewScoringService service = service();
        when(jdbc.queryForList(contains("SELECT MAX(period)"), eq(String.class), eq(1001L), eq("2026-09")))
                .thenReturn(List.of());
        when(jdbc.queryForList(contains("GROUP BY activity_name"), eq(1001L), eq("2026-09")))
                .thenReturn(List.of(Map.of("name", "电力（外购）", "total", new BigDecimal("1"))));

        ReviewScoringService.Result result = service.score(1001L, null, "2026-09");

        assertNull(result.score());
        assertTrue(result.anomalies().isEmpty());
        assertEquals("无历史基准期", result.note());
    }

    @Test
    void reportsNoCurrentDataWithoutScore() {
        ReviewScoringService service = service();
        when(jdbc.queryForList(contains("GROUP BY activity_name"), eq(1001L), eq("2026-09")))
                .thenReturn(List.of());

        ReviewScoringService.Result result = service.score(1001L, null, "2026-09");

        assertNull(result.score());
        assertEquals("无本期活动数据", result.note());
        verify(jdbc, never()).queryForList(contains("SELECT MAX(period)"), eq(String.class),
                eq(1001L), eq("2026-09"));
    }
}
