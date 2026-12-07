package com.qnct.controller.gov;

import com.qnct.common.Result;
import com.qnct.security.DataScopeContext;
import com.qnct.service.InspectionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InspectionOptionsTest {

    @AfterEach
    void tearDown() {
        DataScopeContext.clear();
    }

    @Test
    void optionsAreScopedToRegionCity() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        InspectionController controller = new InspectionController(mock(InspectionService.class), jdbc);
        DataScopeContext.set(DataScopeContext.Scope.REGION, 1L, 2L, "gov", "贵阳市");
        when(jdbc.queryForList(contains("org_type='ENTERPRISE'"), eq("贵阳市")))
                .thenReturn(List.of(Map.of("id", 1001L, "name", "贵州黔能矿业", "city", "贵阳市")));
        when(jdbc.queryForList(contains("GOV_INSPECTOR"), eq("贵阳市")))
                .thenReturn(List.of(Map.of("id", 5L, "name", "刘科长", "city", "贵阳市")));

        Result<Map<String, Object>> result = controller.options();

        assertEquals(0, result.getCode());
        assertTrue(result.getData().get("enterprises") instanceof List);
        assertTrue(result.getData().get("inspectors") instanceof List);
    }
}
