package com.qnct.service;

import com.qnct.security.LoginUser;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ISSUE-9 回归：AI 快照 SQL 字段与聚合结果。
 */
class AiContextServiceTest {

    @Test
    void enterpriseSnapshotReadsExpectedColumnsAndAggregatesKgToTonnes() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(contains("SUM(emission_co2e)"), eq(1001L))).thenReturn(List.of(
                Map.of("period", "2026-09", "scope", "1", "total", 1500),
                Map.of("period", "2026-09", "scope", "2", "total", 500)
        ));
        when(jdbc.queryForList(contains("activity_name"), eq(1001L), eq("2026-09"))).thenReturn(List.of());
        when(jdbc.queryForObject(anyString(), eq(Long.class))).thenReturn(0L);

        LoginUser user = new LoginUser(1L, "enterprise", "王总", "enterprise", 1001L,
                "贵州黔能矿业有限责任公司", "ROLE_ENTERPRISE", "ORG");
        String snapshot = new AiContextService(jdbc).snapshot(user, "zh");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(sql.capture(), eq(1001L));
        assertTrue(sql.getValue().contains("SELECT period, scope, SUM(emission_co2e)"));
        assertTrue(sql.getValue().contains("FROM ent_activity_data"));
        assertTrue(snapshot.contains("2026-09=2.0"), "1500+500kg 必须聚合为 2.0t，实际=" + snapshot);
    }
}
