package com.qnct.controller.gov;

import com.qnct.common.Result;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ScreenControllerTest {

    @Mock
    private JdbcTemplate jdbc;

    @Test
    void summaryUsesDatabaseMetricsAndYearlyRow() throws Exception {
        ScreenController controller = new ScreenController(jdbc);
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class)))
                .thenReturn(12L, 8L, 3L, 1L);
        when(jdbc.queryForObject(anyString(), eq(BigDecimal.class), any(Object[].class)))
                .thenReturn(new BigDecimal("1234.5"));
        when(jdbc.queryForObject(anyString(), ArgumentMatchers.<RowMapper<BigDecimal[]>>any(),
                any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    ResultSet resultSet = mock(ResultSet.class);
                    when(resultSet.getBigDecimal(1)).thenReturn(new BigDecimal("120"));
                    when(resultSet.getBigDecimal(2)).thenReturn(new BigDecimal("100"));
                    RowMapper<BigDecimal[]> mapper = invocation.getArgument(1);
                    return mapper.mapRow(resultSet, 0);
                });

        Result<Map<String, Object>> result = controller.summary();

        assertEquals(0, result.getCode());
        assertEquals(12L, result.getData().get("enterprises"));
        assertEquals("66.7%", result.getData().get("covered"));
        assertEquals(20.0, result.getData().get("yearOnYear"));

        ArgumentCaptor<String> totalSql = ArgumentCaptor.forClass(String.class);
        verify(jdbc, atLeastOnce()).queryForObject(totalSql.capture(), eq(BigDecimal.class),
                any(Object[].class));
        assertTrue(totalSql.getAllValues().stream()
                .anyMatch(sql -> sql.contains("a.period >= ? AND a.period < ?")));
        assertFalse(totalSql.getAllValues().stream().anyMatch(sql -> sql.contains("LEFT(a.period")));

        ArgumentCaptor<String> yearlySql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForObject(yearlySql.capture(),
                ArgumentMatchers.<RowMapper<BigDecimal[]>>any(), any(), any(), any(), any());
        assertTrue(yearlySql.getValue().contains("a.period >= ? AND a.period < ?"));
        assertFalse(yearlySql.getValue().contains("LEFT(a.period"));
    }
}
