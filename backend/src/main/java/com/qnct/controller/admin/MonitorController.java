package com.qnct.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.entity.SysApiInvokeLog;
import com.qnct.mapper.SysApiInvokeLogMapper;
import com.qnct.service.MetricsService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/monitor")
public class MonitorController {

    private final MetricsService metrics;
    private final JdbcTemplate jdbc;
    private final SysApiInvokeLogMapper apiLogMapper;

    public MonitorController(MetricsService metrics, JdbcTemplate jdbc, SysApiInvokeLogMapper apiLogMapper) {
        this.metrics = metrics;
        this.jdbc = jdbc;
        this.apiLogMapper = apiLogMapper;
    }

    @GetMapping("/metrics")
    public Result<Map<String, Object>> metrics() {
        Map<String, Object> out = new LinkedHashMap<>(metrics.snapshot());
        out.put("collectedAt", LocalDateTime.now().toString());
        return Result.ok(out);
    }

    @GetMapping("/history")
    public Result<Map<String, Object>> history() {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT DATE_FORMAT(collect_time, '%H:%i') AS time,
                       MAX(CASE WHEN metric_type = 'CPU' THEN metric_value END) AS cpu,
                       MAX(CASE WHEN metric_type = 'MEM' THEN metric_value END) AS mem,
                       MAX(CASE WHEN metric_type = 'API_QPS' THEN metric_value END) AS qps
                FROM sys_server_metric
                GROUP BY time
                ORDER BY MIN(collect_time) DESC
                LIMIT 30
                """);
        Collections.reverse(rows);
        List<String> times = new ArrayList<>();
        List<Double> cpu = new ArrayList<>();
        List<Double> mem = new ArrayList<>();
        List<Integer> qps = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            times.add(String.valueOf(row.get("time")));
            cpu.add(number(row.get("cpu")));
            mem.add(number(row.get("mem")));
            qps.add((int) Math.round(number(row.get("qps"))));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("times", times);
        out.put("cpu", cpu);
        out.put("mem", mem);
        out.put("qps", qps);
        return Result.ok(out);
    }

    @GetMapping("/apis")
    public Result<List<Map<String, Object>>> apis() {
        List<SysApiInvokeLog> logs = apiLogMapper.selectList(new LambdaQueryWrapper<SysApiInvokeLog>()
                .orderByDesc(SysApiInvokeLog::getCreateTime).last("LIMIT 1000"));
        Map<String, List<SysApiInvokeLog>> grouped = new LinkedHashMap<>();
        for (SysApiInvokeLog log : logs) {
            grouped.computeIfAbsent(log.getApiType(), ignored -> new ArrayList<>()).add(log);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        grouped.forEach((apiType, items) -> {
            long calls = items.size();
            long failures = items.stream().filter(item -> Integer.valueOf(0).equals(item.getSuccess())).count();
            double average = items.stream().mapToInt(item -> item.getDurationMs() == null ? 0 : item.getDurationMs())
                    .average().orElse(0);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("path", apiType);
            row.put("name", apiType);
            row.put("source", apiType);
            row.put("calls", calls);
            row.put("avgMs", Math.round(average));
            row.put("err", String.format("%.1f%%", calls == 0 ? 0 : failures * 100.0 / calls));
            out.add(row);
        });
        return Result.ok(out);
    }

    @GetMapping("/sessions")
    public Result<List<Map<String, Object>>> sessions() {
        return Result.ok(List.of(
                Map.of("user", "系统管理员", "role", "超级管理员", "ip", "10.20.1.9", "loginAt", "08:52", "active", "3min前"),
                Map.of("user", "李处长", "role", "省厅审批员", "ip", "10.10.3.21", "loginAt", "09:10", "active", "1min前"),
                Map.of("user", "陈主任", "role", "核查复核员", "ip", "172.16.8.7", "loginAt", "09:47", "active", "12min前"),
                Map.of("user", "王总", "role", "企业管理员", "ip", "223.104.19.6", "loginAt", "09:03", "active", "刚刚")));
    }

    @PostMapping("/refresh")
    public Result<Map<String, Object>> refresh() {
        throw new BizException(501, "在线会话统计未实现");
    }

    private double number(Object value) {
        return value == null ? 0 : ((Number) value).doubleValue();
    }
}
