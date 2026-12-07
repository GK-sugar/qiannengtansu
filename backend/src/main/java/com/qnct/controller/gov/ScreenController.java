package com.qnct.controller.gov;

import com.qnct.common.Result;
import com.qnct.security.DataScopeContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/gov/screen")
public class ScreenController {

    private final JdbcTemplate jdbc;

    public ScreenController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/summary")
    public Result<Map<String, Object>> summary() {
        String city = DataScopeContext.regionCity();
        boolean scoped = city != null;
        Object[] cityArgs = scoped ? new Object[]{city} : new Object[0];
        String andCity = scoped ? " AND o.city = ?" : "";
        int year = LocalDate.now().getYear();

        Long enterprises = jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_org o
                WHERE o.org_type = 'ENTERPRISE' AND o.deleted = 0
                """ + andCity, Long.class, cityArgs);
        Long coveredEnterprises = jdbc.queryForObject("""
                SELECT COUNT(DISTINCT a.org_id)
                FROM ent_activity_data a
                JOIN sys_org o ON o.id = a.org_id AND o.deleted = 0
                WHERE o.org_type = 'ENTERPRISE' AND a.deleted = 0
                """ + andCity, Long.class, cityArgs);
        // 总量与同比统一按当年口径（此前总量把历年数据全部相加，与"同比"口径不一致）
        BigDecimal totalEmission = jdbc.queryForObject("""
                SELECT COALESCE(SUM(a.emission_co2e), 0) / 1000.0
                FROM ent_activity_data a
                JOIN sys_org o ON o.id = a.org_id AND o.deleted = 0
                WHERE o.org_type = 'ENTERPRISE' AND a.deleted = 0
                  AND a.period >= ? AND a.period < ?
                """ + andCity, BigDecimal.class,
                scoped ? new Object[]{String.valueOf(year), String.valueOf(year + 1), city}
                        : new Object[]{String.valueOf(year), String.valueOf(year + 1)});
        Long pendingReviews = jdbc.queryForObject("""
                SELECT COUNT(*) FROM gov_review_task t
                JOIN sys_org o ON o.id = t.source_org_id AND o.deleted = 0
                WHERE t.status IN ('PENDING', 'ALERT')
                """ + andCity, Long.class, cityArgs);
        Long highAlerts = jdbc.queryForObject("""
                SELECT COUNT(*) FROM gov_anomaly_alert a
                JOIN sys_org o ON o.id = a.org_id AND o.deleted = 0
                WHERE a.status = 'PENDING' AND a.alert_level = 'HIGH'
                """ + andCity, Long.class, cityArgs);

        List<Object> yearlyArgs = new java.util.ArrayList<>();
        yearlyArgs.add(String.valueOf(year));
        yearlyArgs.add(String.valueOf(year + 1));
        yearlyArgs.add(String.valueOf(year - 1));
        yearlyArgs.add(String.valueOf(year));
        if (scoped) {
            yearlyArgs.add(city);
        }
        BigDecimal[] yearly = jdbc.queryForObject("""
                SELECT COALESCE(SUM(CASE WHEN a.period >= ? AND a.period < ? THEN a.emission_co2e ELSE 0 END), 0),
                       COALESCE(SUM(CASE WHEN a.period >= ? AND a.period < ? THEN a.emission_co2e ELSE 0 END), 0)
                FROM ent_activity_data a
                JOIN sys_org o ON o.id = a.org_id AND o.deleted = 0
                WHERE o.org_type = 'ENTERPRISE' AND a.deleted = 0
                """ + andCity, (rs, rowNum) -> new BigDecimal[] {rs.getBigDecimal(1), rs.getBigDecimal(2)},
                yearlyArgs.toArray());
        BigDecimal current = yearly[0];
        BigDecimal previous = yearly[1];
        Double yearOnYear = previous.signum() == 0 ? null
                : current.subtract(previous).multiply(BigDecimal.valueOf(100)).divide(previous, 2, RoundingMode.HALF_UP).doubleValue();
        long enterpriseCount = enterprises == null ? 0 : enterprises;
        long coveredCount = coveredEnterprises == null ? 0 : coveredEnterprises;
        double coverage = enterpriseCount == 0 ? 0 : coveredCount * 100.0 / enterpriseCount;

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("enterprises", enterpriseCount);
        out.put("covered", String.format("%.1f%%", coverage));
        out.put("totalEmission", totalEmission);
        out.put("yearOnYear", yearOnYear);
        out.put("pendingReviews", pendingReviews == null ? 0 : pendingReviews);
        out.put("highAlerts", highAlerts == null ? 0 : highAlerts);
        return Result.ok(out);
    }

    @GetMapping("/by-city")
    public Result<List<Map<String, Object>>> byCity() {
        String city = DataScopeContext.regionCity();
        int year = LocalDate.now().getYear();
        String sql = """
                SELECT o.city AS name, COALESCE(SUM(a.emission_co2e), 0) / 1000.0 AS value
                FROM ent_activity_data a
                JOIN sys_org o ON o.id = a.org_id AND o.deleted = 0
                WHERE o.org_type = 'ENTERPRISE' AND o.city IS NOT NULL AND a.deleted = 0
                  AND a.period >= ? AND a.period < ?
                """ + (city == null ? "" : " AND o.city = ?") + """
                GROUP BY o.city
                ORDER BY value DESC
                """;
        Object[] args = city == null ? new Object[]{String.valueOf(year), String.valueOf(year + 1)}
                : new Object[]{String.valueOf(year), String.valueOf(year + 1), city};
        return Result.ok(jdbc.query(sql, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", rs.getString("name"));
            row.put("value", rs.getBigDecimal("value"));
            return row;
        }, args));
    }

    @GetMapping("/ranking")
    public Result<List<Map<String, Object>>> ranking() {
        String city = DataScopeContext.regionCity();
        String sql = """
                SELECT o.industry_type AS name, COALESCE(SUM(a.emission_co2e), 0) / 1000.0 AS value
                FROM ent_activity_data a
                JOIN sys_org o ON o.id = a.org_id AND o.deleted = 0
                WHERE o.org_type = 'ENTERPRISE' AND o.industry_type IS NOT NULL AND a.deleted = 0
                """ + (city == null ? "" : " AND o.city = ?") + """
                GROUP BY o.industry_type
                ORDER BY value DESC
                """;
        List<Map<String, Object>> rows = jdbc.query(sql, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", rs.getString("name"));
            row.put("value", rs.getBigDecimal("value"));
            return row;
        }, city == null ? new Object[0] : new Object[]{city});
        BigDecimal total = rows.stream().map(row -> (BigDecimal) row.get("value"))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        for (Map<String, Object> row : rows) {
            BigDecimal value = (BigDecimal) row.get("value");
            row.put("ratio", total.signum() == 0 ? BigDecimal.ZERO
                    : value.multiply(BigDecimal.valueOf(100)).divide(total, 2, RoundingMode.HALF_UP));
        }
        return Result.ok(rows);
    }

    @GetMapping("/events")
    public Result<List<Map<String, Object>>> events() {
        String city = DataScopeContext.regionCity();
        String sql = """
                SELECT real_name, username, module, action, operate_time
                FROM sys_audit_log
                WHERE action IS NOT NULL AND action <> ''
                """ + (city == null ? "" : " AND org_id IN (SELECT id FROM sys_org WHERE city = ? AND deleted = 0)") + """
                ORDER BY operate_time DESC LIMIT 20
                """;
        return Result.ok(jdbc.query(sql, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            String realName = rs.getString("real_name");
            String username = rs.getString("username");
            String operator = realName == null || realName.isBlank() ? username : realName;
            String action = rs.getString("action");
            String module = rs.getString("module");
            row.put("time", rs.getTimestamp("operate_time").toLocalDateTime()
                    .format(DateTimeFormatter.ofPattern("HH:mm")));
            row.put("text", (operator == null ? "" : operator + " · ") + action
                    + (module == null || module.isBlank() ? "" : " · " + module));
            return row;
        }, city == null ? new Object[0] : new Object[]{city}));
    }
}
