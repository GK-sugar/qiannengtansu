package com.qnct.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.common.BizException;
import com.qnct.common.PageResult;
import com.qnct.common.Result;
import com.qnct.entity.SysAuditLog;
import com.qnct.mapper.SysAuditLogMapper;
import com.qnct.service.HashChainService;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/admin/audit-center")
public class AuditCenterController {

    private final SysAuditLogMapper auditMapper;
    private final HashChainService hashChain;
    private final ObjectMapper objectMapper;

    public AuditCenterController(SysAuditLogMapper auditMapper, HashChainService hashChain, ObjectMapper objectMapper) {
        this.auditMapper = auditMapper;
        this.hashChain = hashChain;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/logs")
    public Result<PageResult<SysAuditLog>> logs(@RequestParam(defaultValue = "1") long page,
                                                @RequestParam(defaultValue = "10") long size,
                                                @RequestParam(required = false) String module,
                                                @RequestParam(required = false) String kw) {
        var query = new LambdaQueryWrapper<SysAuditLog>()
                .eq(module != null && !module.isBlank(), SysAuditLog::getModule, module)
                .and(kw != null && !kw.isBlank(), wrapper -> wrapper
                        .like(SysAuditLog::getUsername, kw).or().like(SysAuditLog::getAction, kw))
                .orderByDesc(SysAuditLog::getOperateTime);
        return Result.ok(PageResult.of(auditMapper.selectPage(new Page<>(page, size), query)));
    }

    @GetMapping("/changes/{id}")
    public Result<Map<String, Object>> change(@PathVariable Long id) {
        SysAuditLog log = auditMapper.selectById(id);
        if (log == null) throw new BizException(404, "审计日志不存在");
        Object before = parseJson(log.getRequestParams());
        Object after = parseJson(log.getResult());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", log.getId());
        out.put("module", log.getModule());
        out.put("operator", log.getRealName() == null || log.getRealName().isBlank()
                ? log.getUsername() : log.getRealName());
        out.put("time", log.getOperateTime());
        out.put("before", before);
        out.put("after", after);
        out.put("changedFields", changedFields(before, after));
        out.put("hashChainSeq", null);
        return Result.ok(out);
    }

    @GetMapping("/hash/resources")
    public Result<List<Map<String, Object>>> hashResources() {
        List<HashChainService.HashVerifyResult> results = hashChain.verifyAll().stream()
                .sorted((left, right) -> Long.compare(right.blockSeq(), left.blockSeq()))
                .limit(100).toList();
        List<Map<String, Object>> out = new ArrayList<>();
        for (HashChainService.HashVerifyResult result : results) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("blockSeq", result.blockSeq());
            row.put("name", result.bizType() + " / " + result.bizNo());
            row.put("snap", result.nowHash().substring(0, Math.min(24, result.nowHash().length())) + "…");
            row.put("chainHash", result.chainHash());
            row.put("nowHash", result.nowHash());
            row.put("status", result.ok() ? "ok" : "bad");
            out.add(row);
        }
        return Result.ok(out);
    }

    @PostMapping("/hash/verify")
    public Result<Map<String, Object>> verify() {
        List<HashChainService.HashVerifyResult> results = hashChain.verifyAll();
        long bad = results.stream().filter(result -> !result.ok()).count();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", results.size());
        out.put("bad", bad);
        out.put("verifiedAt", LocalDateTime.now().toString());
        out.put("results", results);
        return Result.ok(out);
    }

    @PostMapping("/hash/fingerprint")
    public Result<Map<String, Object>> fingerprint(@RequestBody Map<String, Object> body) {
        String bizType = String.valueOf(body.getOrDefault("bizType", "CUSTOM"));
        String bizNo = String.valueOf(body.getOrDefault("bizNo", "SNAP"));
        return Result.ok(Map.of("fingerprint", hashChain.fingerprint(bizType, bizNo, body)));
    }

    private Object parseJson(String value) {
        if (value == null || value.isBlank()) return Map.of();
        try {
            return objectMapper.readValue(value, Object.class);
        } catch (JsonProcessingException e) {
            throw new BizException(500, "审计快照 JSON 解析失败：" + e.getMessage());
        }
    }

    private List<String> changedFields(Object before, Object after) {
        if (!(before instanceof Map<?, ?> left) || !(after instanceof Map<?, ?> right)) return List.of();
        Set<String> keys = new java.util.HashSet<>();
        left.keySet().forEach(key -> keys.add(String.valueOf(key)));
        right.keySet().forEach(key -> keys.add(String.valueOf(key)));
        return keys.stream().filter(key -> !java.util.Objects.equals(left.get(key), right.get(key))).sorted().toList();
    }
}
