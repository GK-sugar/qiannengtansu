package com.qnct.service.impl;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * ISSUE-39：能效对标必须用企业真实活动数据折标计算 actual，不能用 null 占位。
 */
class EnergyBenchmarkServiceImplTest {

    private static final long ORG_ID = 1001L;

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final EnergyBenchmarkServiceImpl service = new EnergyBenchmarkServiceImpl(jdbc);

    @Test
    void mapsChineseIndustryLabelToBenchmarkCode() {
        when(jdbc.queryForList(contains("FROM sys_org"), eq(ORG_ID)))
                .thenReturn(List.of(Map.of("industry_type", "电解铝")));
        when(jdbc.queryForList(contains("FROM energy_benchmark"), any(Object[].class)))
                .thenAnswer(invocation -> {
                    Object industry = invocation.getArgument(1);
                    return "ALUMINUM".equals(industry) ? List.of(benchmarkRow()) : List.of();
                });
        when(jdbc.queryForList(contains("FROM sys_dict_item"), eq(String.class), eq("电解铝")))
                .thenReturn(List.of("ALUMINUM"));
        when(jdbc.queryForList(contains("MAX(LEFT(period,4))"), eq(String.class), eq(ORG_ID)))
                .thenReturn(List.of("2026"));
        when(jdbc.queryForList(contains("FROM sys_dict_item"), eq(String.class), eq("ALUMINUM_INGOT")))
                .thenReturn(List.of("原铝锭"));
        when(jdbc.queryForList(contains("FROM ent_product"), eq(ORG_ID), eq("原铝锭")))
                .thenReturn(List.of(Map.of("qty", new BigDecimal("310000"), "unit", "1t")));
        when(jdbc.queryForList(contains("product_id IN"), eq(ORG_ID), eq("2026-%"), eq(ORG_ID), eq("原铝锭")))
                .thenReturn(List.of(Map.of("activity_name", "原煤", "unit", "t",
                        "qty", new BigDecimal("1000"))));

        List<Map<String, Object>> result = service.benchmarkOrg(ORG_ID);

        assertEquals(1, result.size());
        assertEquals("ALUMINUM", result.get(0).get("industry"));
        assertEquals(2.3042, ((BigDecimal) result.get(0).get("actual")).doubleValue(), 0.0001);
    }

    @Test
    void unmatchedIndustryReturnsExplicitNoBenchmark() {
        when(jdbc.queryForList(contains("FROM sys_org"), eq(ORG_ID)))
                .thenReturn(List.of(Map.of("industry_type", "未知行业")));
        when(jdbc.queryForList(contains("FROM energy_benchmark"), any(Object[].class)))
                .thenReturn(List.of());
        when(jdbc.queryForList(contains("FROM sys_dict_item"), eq(String.class), eq("未知行业")))
                .thenReturn(List.of());

        List<Map<String, Object>> result = service.benchmarkOrg(ORG_ID);

        assertEquals(1, result.size());
        assertEquals("NO_BENCHMARK", result.get(0).get("level"));
        assertNull(result.get(0).get("actual"));
        assertTrue(String.valueOf(result.get(0).get("msg")).contains("未知行业"));
    }

    private Map<String, Object> benchmarkRow() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("product", "ALUMINUM_INGOT");
        row.put("metric", "吨铝锭综合能耗");
        row.put("unit", "kgce/t");
        row.put("benchmark_value", new BigDecimal("16500"));
        row.put("upper_alert", new BigDecimal("16500"));
        row.put("upper_warning", new BigDecimal("19800"));
        row.put("upper_blacklist", new BigDecimal("24750"));
        row.put("standard_code", "GB 21346-2024");
        return row;
    }

    private void stubBaseline() {
        when(jdbc.queryForList(contains("FROM sys_org"), eq(ORG_ID)))
                .thenReturn(List.of(Map.of("industry_type", "ALUMINUM")));
        when(jdbc.queryForList(contains("FROM energy_benchmark"), any(Object[].class)))
                .thenReturn(List.of(benchmarkRow()));
        when(jdbc.queryForList(contains("MAX(LEFT(period,4))"), eq(String.class), eq(ORG_ID)))
                .thenReturn(List.of("2026"));
        when(jdbc.queryForList(contains("FROM sys_dict_item"), eq(String.class), eq("ALUMINUM_INGOT")))
                .thenReturn(List.of("原铝锭"));
        when(jdbc.queryForList(contains("FROM ent_product"), eq(ORG_ID), eq("原铝锭")))
                .thenReturn(List.of(Map.of("qty", new BigDecimal("310000"), "unit", "1t")));
    }

    @Test
    void computesActualFromActivityDataAndOutput() {
        stubBaseline();
        when(jdbc.queryForList(contains("product_id IN"), eq(ORG_ID), eq("2026-%"), eq(ORG_ID), eq("原铝锭")))
                .thenReturn(List.of(
                        Map.of("activity_name", "原煤", "unit", "t", "qty", new BigDecimal("1000")),
                        Map.of("activity_name", "电力（外购）", "unit", "万kWh", "qty", new BigDecimal("100"))));

        List<Map<String, Object>> result = service.benchmarkOrg(ORG_ID);

        assertEquals(1, result.size());
        Map<String, Object> row = result.get(0);
        // 1000 t 原煤 × 714.3 + 100 万kWh × 1229 = 837,200 kgce；÷ 310,000 t = 2.7006 kgce/t
        assertEquals(2.7006, ((BigDecimal) row.get("actual")).doubleValue(), 0.00001);
        assertEquals("BENCHMARK", row.get("level"));
        assertEquals("2026", row.get("actualPeriod"));
        assertEquals(0, new BigDecimal("837200").compareTo((BigDecimal) row.get("actualEnergyKgce")));
        assertTrue(String.valueOf(row.get("actualBasis")).contains("产品活动数据"));
    }

    @Test
    void fallsBackToWholePlantEnergyWhenProductRowsMissing() {
        stubBaseline();
        when(jdbc.queryForList(contains("product_id IN"), eq(ORG_ID), eq("2026-%"), eq(ORG_ID), eq("原铝锭")))
                .thenReturn(List.of());
        when(jdbc.queryForList(contains("FROM ent_activity_data"), eq(ORG_ID), eq("2026-%")))
                .thenReturn(List.of(Map.of("activity_name", "原煤", "unit", "t",
                        "qty", new BigDecimal("500"))));

        List<Map<String, Object>> result = service.benchmarkOrg(ORG_ID);

        assertEquals(1.1521, ((BigDecimal) result.get(0).get("actual")).doubleValue(), 0.00001);
        assertTrue(String.valueOf(result.get(0).get("actualBasis")).contains("全厂活动数据"));
    }

    @Test
    void unknownEnergyTypeFailsClosed() {
        stubBaseline();
        when(jdbc.queryForList(contains("product_id IN"), eq(ORG_ID), eq("2026-%"), eq(ORG_ID), eq("原铝锭")))
                .thenReturn(List.of(Map.of("activity_name", "生物质", "unit", "t",
                        "qty", new BigDecimal("10"))));

        List<Map<String, Object>> result = service.benchmarkOrg(ORG_ID);

        assertNull(result.get(0).get("actual"));
        assertEquals("NO_DATA", result.get(0).get("level"));
        assertTrue(String.valueOf(result.get(0).get("msg")).contains("折标系数"));
    }

    @Test
    void noActivityDataReturnsNullActual() {
        when(jdbc.queryForList(contains("FROM sys_org"), eq(ORG_ID)))
                .thenReturn(List.of(Map.of("industry_type", "ALUMINUM")));
        when(jdbc.queryForList(contains("FROM energy_benchmark"), any(Object[].class)))
                .thenReturn(List.of(benchmarkRow()));
        when(jdbc.queryForList(contains("MAX(LEFT(period,4))"), eq(String.class), eq(ORG_ID)))
                .thenReturn(List.of());

        List<Map<String, Object>> result = service.benchmarkOrg(ORG_ID);

        assertNull(result.get(0).get("actual"));
        assertEquals("NO_DATA", result.get(0).get("level"));
    }

    /**
     * ISSUE-61 回归：底层 SQL/表名等异常原文不得进入接口响应，只返回固定业务文案。
     */
    @Test
    void rawExceptionMessageIsNotLeakedToResponse() {
        stubBaseline();
        when(jdbc.queryForList(contains("FROM sys_dict_item"), eq(String.class), eq("ALUMINUM_INGOT")))
                .thenThrow(new RuntimeException(
                        "SQLSyntaxErrorException: SELECT item_label FROM sys_dict_item WHERE dict_code='PRODUCT_CATEGORY'"));

        List<Map<String, Object>> result = service.benchmarkOrg(ORG_ID);

        String msg = String.valueOf(result.get(0).get("msg"));
        assertEquals("实际值不可计算，请检查能耗/产量数据", msg);
        assertTrue(!msg.contains("SELECT") && !msg.contains("sys_dict_item"), msg);
    }
}
