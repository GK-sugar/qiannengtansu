package com.qnct.controller.agency;

import com.qnct.common.Result;
import com.qnct.service.EnergyBenchmarkService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/energy")
public class EnergyBenchmarkController {

    private final EnergyBenchmarkService service;

    public EnergyBenchmarkController(EnergyBenchmarkService service) {
        this.service = service;
    }

    /** 基准库列表 */
    @GetMapping("/benchmarks")
    public Result<List<Map<String, Object>>> list(
            @RequestParam(required = false) String industry,
            @RequestParam(required = false) String product) {
        return Result.ok(service.benchmarks(industry, product));
    }

    /** 单条对标计算（前端表单调） */
    @PostMapping("/benchmark/calc")
    public Result<Map<String, Object>> calc(@RequestBody Map<String, Object> body) {
        return Result.ok(service.benchmark(
                (String) body.get("industry"),
                (String) body.get("product"),
                (String) body.get("metric"),
                ((Number) body.get("actual")).doubleValue()));
    }

    /** 按 org 批量对标（企业端首页卡）：可用 period=YYYY 指定年度，缺省取最新活动数据年度 */
    @GetMapping("/benchmark/org/{orgId}")
    public Result<List<Map<String, Object>>> byOrg(@PathVariable Long orgId,
                                                   @RequestParam(required = false) String period) {
        return Result.ok(service.benchmarkOrg(orgId, period));
    }
}
