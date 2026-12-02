package com.qnct.controller.enterprise;

import com.qnct.common.Result;
import com.qnct.security.SecurityUtils;
import com.qnct.service.Scope3Service;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 企业端 · Scope 3 供应链碳排放分摊
 * GET /summary  按 Scope 3 子类别聚合本企业分摊结果
 * POST /calculate  触发一次完整重算（逐条更新 sc_material_flow.allocated_emission）
 */
@RestController
@RequestMapping("/api/v1/enterprise/scope3")
public class Scope3Controller {

    private final Scope3Service scope3Service;

    public Scope3Controller(Scope3Service scope3Service) {
        this.scope3Service = scope3Service;
    }

    @GetMapping("/summary")
    public Result<List<Map<String, Object>>> summary() {
        return Result.ok(scope3Service.getScope3Summary(SecurityUtils.orgId()));
    }

    @PostMapping("/calculate")
    public Result<Map<String, Object>> calculate() {
        return Result.ok(scope3Service.calculateScope3(SecurityUtils.orgId()));
    }
}
