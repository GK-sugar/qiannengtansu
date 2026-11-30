package com.qnct.controller.gov;

import com.qnct.common.Result;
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
        Long enterprises = jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_org
                WHERE org_type = 'ENTERPRISE' AND deleted = 0
                """, Long.class);
        Long coveredEnterprises = jdbc.queryForObject("""
                SELECT COUNT(DISTINCT a.org_id)
                FROM ent_activity_data a
                JOIN sys_org o ON o.id = a.org_id AND o.deleted = 0
                WHERE o.org_type = 'ENTERPRISE' AND a.deleted = 0
                """, Long.class);
        BigDecimal totalEmission = jdbc.queryForObject("""
                SELECT COALESCE(SUM(a.emission_co2e), 0) / 1000.0
                FROM ent_activity_data a
                JOIN sys_org o ON o.id = a.org_id AND o.deleted = 0
                WHERE o.org_type = 'ENTERPRISE' AND a.deleted = 0
                """, BigDecimal.class);
        Long pendingReviews = jdbc.queryForObject("""
                SELECT COUNT(*) FROM gov_review_task
                WHERE status IN ('PENDING', 'ALERT')
                """, Long.class);
        Long highAlerts = jdbc.queryForObject("""
                SELECT COUNT(*) FROM gov_anomaly_alert
                WHERE status = 'PENDING' AND alert_level = 'HIGH'
                """, Long.class);

        int year = LocalDate.now().getYear();
        BigDecimal[] yearly = jdbc.queryForObject("""
                SELECT COALESCE(SUM(CASE WHEN LEFT(a.period, 4) = ? THEN a.emission_co2e ELSE 0 END), 0),
                       COALESCE(SUM(CASE WHEN LEFT(a.period, 4) = ? THEN a.emission_co2e ELSE 0 END), 0)
                FROM ent_activity_data a
                JOIN sys_org o ON o.id = a.org_id AND o.deleted = 0
                WHERE o.org_type = 'ENTERPRISE' AND a.deleted = 0
                """, (rs, rowNum) -> new BigDecimal[] {rs.getBigDecimal(1), rs.getBigDecimal(2)},
                String.valueOf(year), String.valueOf(year - 1));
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
        return Result.ok(jdbc.query("""
                SELECT o.city AS name, COALESCE(SUM(a.emission_co2e), 0) / 1000.0 AS value
                FROM ent_activity_data a
                JOIN sys_org o ON o.id = a.org_id AND o.deleted = 0
                WHERE o.org_type = 'ENTERPRISE' AND o.city IS NOT NULL AND a.deleted = 0
                GROUP BY o.city
                ORDER BY value DESC
                """, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", rs.getString("name"));
            row.put("value", rs.getBigDecimal("value"));
            return row;
        }));
    }

    @GetMapping("/ranking")
    public Result<List<Map<String, Object>>> ranking() {
        List<Map<String, Object>> rows = jdbc.query("""
                SELECT o.industry_type AS name, COALESCE(SUM(a.emission_co2e), 0) / 1000.0 AS value
                FROM ent_activity_data a
                JOIN sys_org o ON o.id = a.org_id AND o.deleted = 0
                WHERE o.org_type = 'ENTERPRISE' AND o.industry_type IS NOT NULL AND a.deleted = 0
                GROUP BY o.industry_type
                ORDER BY value DESC
                """, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", rs.getString("name"));
            row.put("value", rs.getBigDecimal("value"));
            return row;
        });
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
        return Result.ok(jdbc.query("""
                SELECT real_name, username, module, action, operate_time
                FROM sys_audit_log
                WHERE action IS NOT NULL AND action <> ''
                ORDER BY operate_time DESC LIMIT 20
                """, (rs, rowNum) -> {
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
        }));
    }
}
