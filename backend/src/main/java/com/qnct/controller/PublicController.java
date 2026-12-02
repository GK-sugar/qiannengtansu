package com.qnct.controller;

import com.qnct.common.Result;
import com.qnct.config.RateLimit;
import com.qnct.service.PassportService;
import com.qnct.service.impl.HashChainServiceImpl;
import com.qnct.service.RuleEngineService;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 公开接口（免登录）：
 *  /verify/{token} 扫码验真页：护照信息 + 存证哈希 + 篡改判定（F10/F11）
 */
@RestController
@RequestMapping("/api/v1/public")
public class PublicController {

    private final PassportService passportService;
    private final HashChainServiceImpl hashChain;
    private final RuleEngineService ruleEngine;

    public PublicController(PassportService passportService, HashChainServiceImpl hashChain,
                            RuleEngineService ruleEngine) {
        this.passportService = passportService;
        this.hashChain = hashChain;
        this.ruleEngine = ruleEngine;
    }

    @RateLimit(requests = 20, seconds = 60, key = "public_verify")
    @GetMapping("/verify/{token}")
    public Result<Map<String, Object>> verify(@PathVariable String token) {
        return Result.ok(passportService.verify(token));
    }

    /** 公开公式示例（编号与前端 formulas.ts 的 F1–F13 完全一致） */
    @GetMapping("/formulas")
    public Result<List<Map<String, String>>> formulas() {
        return Result.ok(List.of(
                Map.of("no", "F1", "name", "碳排放基本公式", "formula", "E = AD × EF × GWP"),
                Map.of("no", "F2", "name", "化石燃料燃烧排放", "formula", "E = FC × NCV × CC × OF × 44/12"),
                Map.of("no", "F3", "name", "外购电力隐含排放", "formula", "E = 用电量 × 电网因子 ÷ 1000"),
                Map.of("no", "F4", "name", "运输环节排放", "formula", "E = Σ(载重 × 里程) × 运输因子"),
                Map.of("no", "F5", "name", "总量与碳强度", "formula", "E总 = Σ范围1 + Σ范围2 + Σ范围3；I = E总 ÷ Q产品"),
                Map.of("no", "F6", "name", "智能初审异常波动", "formula", "r = |X本期 − X基准| ÷ max(X基准, ε)"),
                Map.of("no", "F7", "name", "绿色金融信誉分", "formula", "S = 40×完整度 + 25×及时性 + 20×稳定性 + 15×合规"),
                Map.of("no", "F8", "name", "预授信额度", "formula", "Q = Q基准 × k等级"),
                Map.of("no", "F9", "name", "打卡离场判定", "formula", "d = 2R·asin(√(sin²Δφ/2 + cosφ1cosφ2sin²Δλ/2))"),
                Map.of("no", "F10", "name", "哈希链防篡改", "formula", "hᵢ = SHA256(hᵢ₋₁ ‖ dataᵢ ‖ salt)"),
                Map.of("no", "F11", "name", "护照验真签名", "formula", "token = SHA256(passport_no + \":\" + site_salt) 取前 16 位"),
                Map.of("no", "F12", "name", "大屏热力分级", "formula", "等级 = f(市州排放 ÷ 全省总量)，五级分位着色"),
                Map.of("no", "F13", "name", "CBAM 关税影响测算", "formula", "影响额 ≈ Q出口 × I产品 × (1 − f免费配额) × R税率")));
    }

    /** 演示：F6 波动判定在线计算器（公开页辅助） */
    @GetMapping("/anomaly-demo")
    public Result<Map<String, Object>> anomalyDemo(
            @RequestParam(defaultValue = "841.6") BigDecimal current,
            @RequestParam(defaultValue = "657.0") BigDecimal base) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("current", current);
        m.put("base", base);
        m.put("anomalies", ruleEngine.check(List.of(
                new RuleEngineService.Indicator("外购电力", current, base))));
        return Result.ok(m);
    }
}