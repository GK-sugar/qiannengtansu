package com.qnct.controller.enterprise;

import com.qnct.common.Result;
import com.qnct.dto.CalcRequest;
import com.qnct.dto.CalcResultDto;
import com.qnct.security.SecurityUtils;
import com.qnct.service.CarbonCalcService;
import com.qnct.service.HashChainService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 企业端 · 碳排核算（F1~F5 引擎 + F10 结果上链存证）
 */
@RestController
@RequestMapping("/api/v1/enterprise/calc")
public class CarbonCalcController {

    private final CarbonCalcService calcService;
    private final HashChainService hashChain;

    public CarbonCalcController(CarbonCalcService calcService, HashChainService hashChain) {
        this.calcService = calcService;
        this.hashChain = hashChain;
    }

    @PostMapping("/run")
    public Result<CalcResultDto> run(@Valid @RequestBody CalcRequest req) {
        return Result.ok(calcService.calc(req));
    }

    /** 核算报告快照上链（F10 存证，返回链上区块） */
    @PostMapping("/seal")
    public Result<Map<String, Object>> seal(@RequestBody Map<String, Object> snapshot) {
        if (snapshot == null || snapshot.isEmpty()) {
            return Result.fail(400, "核算快照不能为空");
        }
        Long orgId = SecurityUtils.orgId();
        Object snapshotOrgId = snapshot.get("orgId");
        if (snapshotOrgId != null && !String.valueOf(snapshotOrgId).equals(String.valueOf(orgId))) {
            return Result.fail(403, "快照企业身份与当前登录企业不一致");
        }
        String period = String.valueOf(snapshot.getOrDefault("period", "")).trim();
        if (period.isBlank()) {
            return Result.fail(400, "核算期 period 必填");
        }
        Map<String, Object> payload = new LinkedHashMap<>(snapshot);
        payload.put("orgId", orgId);
        long bizId = UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE;
        var block = hashChain.append("CARBON_RESULT", bizId, "CR-" + period,
                payload, SecurityUtils.userId());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("blockSeq", block.getBlockSeq());
        out.put("dataHash", block.getDataHash());
        out.put("sealed", true);
        return Result.ok(out);
    }
}