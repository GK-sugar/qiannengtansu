package com.qnct.controller.agency;

import com.qnct.common.Result;
import com.qnct.security.SecurityUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/agency/packages")
public class AgencyPackageController {

    private final JdbcTemplate jdbc;

    public AgencyPackageController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public Result<List<Map<String, Object>>> list() {
        return Result.ok(jdbc.query("""
                SELECT p.package_no, o.name AS org_name, p.period, p.status,
                       COALESCE(p.submit_time, p.create_time) AS received_at,
                       COUNT(i.id) AS item_count
                FROM data_package p
                JOIN sys_org o ON o.id = p.org_id AND o.deleted = 0
                JOIN passport_application pa ON pa.data_package_id = p.id AND pa.deleted = 0
                LEFT JOIN data_package_item i ON i.package_id = p.id
                WHERE p.deleted = 0 AND (pa.agency_id IS NULL OR pa.agency_id = ?)
                  AND p.status IN ('SUBMITTED', 'REVIEWING', 'RETURNED', 'PASSED')
                GROUP BY p.id, p.package_no, o.name, p.period, p.status,
                         p.submit_time, p.create_time
                ORDER BY received_at DESC
                """, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("no", rs.getString("package_no"));
            row.put("org", rs.getString("org_name"));
            row.put("period", rs.getString("period"));
            row.put("rows", rs.getLong("item_count"));
            row.put("receivedAt", rs.getTimestamp("received_at"));
            row.put("status", rs.getString("status"));
            return row;
        }, SecurityUtils.orgId()));
    }

    @PostMapping("/{no}/accept")
    public Result<Map<String, Object>> accept(@PathVariable String no) {
        return Result.ok(Map.of("no", no, "accepted", true));
    }
}
