package com.qnct.service.impl;

import com.qnct.service.EnergyBenchmarkService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class EnergyBenchmarkServiceImpl implements EnergyBenchmarkService {

    @Qualifier("jdbcTemplate")
    private final JdbcTemplate jdbc;

    public EnergyBenchmarkServiceImpl(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Map<String, Object>> benchmarks(String industry, String product) {
        StringBuilder sql = new StringBuilder("SELECT * FROM energy_benchmark WHERE enabled=1");
        List<Object> args = new ArrayList<>();
        if (industry != null && !industry.isBlank()) { sql.append(" AND industry=?"); args.add(industry); }
        if (product != null && !product.isBlank()) { sql.append(" AND (product=? OR product IS NULL)"); args.add(product); }
        sql.append(" ORDER BY industry, product, metric");
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    @Override
    public Map<String, Object> benchmark(String industry, String product, String metric, double actual) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM energy_benchmark WHERE industry=? AND (product=? OR product IS NULL) AND metric=? AND enabled=1 ORDER BY product IS NULL, product LIMIT 1",
                industry, product, metric);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("industry", industry);
        out.put("product", product);
        out.put("metric", metric);
        out.put("actual", actual);
        if (rows.isEmpty()) {
            out.put("hit", false);
            out.put("level", "NO_BENCHMARK");
            out.put("msg", "该行业/产品/指标未配置能效基准");
            return out;
        }
        Map<String, Object> bm = rows.get(0);
        double bench = ((Number) bm.get("benchmark_value")).doubleValue();
        double alert = bm.get("upper_alert") != null ? ((Number) bm.get("upper_alert")).doubleValue() : bench;
        double warn  = bm.get("upper_warning") != null ? ((Number) bm.get("upper_warning")).doubleValue() : bench * 1.2;
        double black = bm.get("upper_blacklist") != null ? ((Number) bm.get("upper_blacklist")).doubleValue() : bench * 1.5;
        out.put("hit", true);
        out.put("benchmark_value", bench);
        out.put("upper_alert", alert);
        out.put("upper_warning", warn);
        out.put("upper_blacklist", black);
        out.put("exceed_ratio", bench > 0 ? (actual - bench) / bench : 0);
        out.put("standard_code", bm.get("standard_code"));
        String level;
        if (actual <= alert) level = "BENCHMARK";
        else if (actual <= warn) level = "ATTENTION";
        else if (actual <= black) level = "WARNING";
        else level = "BLACKLIST";
        out.put("level", level);
        out.put("levelLabel", switch (level) {
            case "BENCHMARK" -> "标杆达标";
            case "ATTENTION" -> "关注告警";
            case "WARNING" -> "预警超标";
            case "BLACKLIST" -> "黑名单";
            default -> level;
        });
        return out;
    }

    @Override
    public List<Map<String, Object>> benchmarkOrg(Long orgId) {
        // 简化：按 ent_activity_data 最近 30 天的活动汇总（按 ENERGY_TYPE）
        // 真正对标需活动数据里有单位产品能耗字段 — 先返回 org 所属行业的基准列表 + "无实际能耗" 占位
        List<Map<String, Object>> org = jdbc.queryForList(
                "SELECT org_type, industry1 FROM sys_org WHERE id=?", orgId);
        if (org.isEmpty()) return Collections.emptyList();
        String industry = (String) org.get(0).get("industry1");
        if (industry == null) industry = "COAL_MINING";
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> bm : benchmarks(industry, null)) {
            double placeholderActual = ((Number) bm.get("benchmark_value")).doubleValue() * 0.95; // 占位：假设达标
            list.add(benchmark(industry, (String) bm.get("product"), (String) bm.get("metric"), placeholderActual));
        }
        return list;
    }
}
