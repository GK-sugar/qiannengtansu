package com.qnct.controller.admin;

import com.qnct.common.Result;
import com.qnct.service.MetricsService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/monitor")
public class MonitorController {

    private final MetricsService metrics;
    private final JdbcTemplate jdbc;

    public MonitorController(MetricsService metrics, JdbcTemplate jdbc) {
        this.metrics = metrics;
        this.jdbc = jdbc;
    }

    @GetMapping("/metrics")
    public Result<Map<String, Object>> metrics() {
        Map<String, Object> out = new LinkedHashMap<>(metrics.snapshot());
        out.put("collectedAt", LocalDateTime.now().toString());
        return Result.ok(out);
    }

    /** 在线会话：最近 30 分钟内有认证请求的真实用户（JWT 活跃时间，非模拟会话）。 */
    @GetMapping("/sessions")
    public Result<List<Map<String, Object>>> sessions() {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT u.id, u.username, u.real_name, u.user_type, u.status, "
                        + "u.last_login_time, u.last_login_ip, u.last_active_time, o.name AS org_name "
                        + "FROM sys_user u LEFT JOIN sys_org o ON o.id=u.org_id AND o.deleted=0 "
                        + "WHERE u.deleted=0 AND u.last_active_time >= DATE_SUB(NOW(), INTERVAL 30 MINUTE) "
                        + "ORDER BY u.last_active_time DESC LIMIT 100");
        return Result.ok(rows);
    }
}
