package com.qnct.controller.admin;

import com.qnct.common.Result;
import com.qnct.service.MetricsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/monitor")
public class MonitorController {

    private final MetricsService metrics;

    public MonitorController(MetricsService metrics) {
        this.metrics = metrics;
    }

    @GetMapping("/metrics")
    public Result<Map<String, Object>> metrics() {
        Map<String, Object> out = new LinkedHashMap<>(metrics.snapshot());
        out.put("collectedAt", LocalDateTime.now().toString());
        return Result.ok(out);
    }
}
