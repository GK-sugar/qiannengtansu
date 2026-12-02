package com.qnct.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.common.BizException;
import com.qnct.common.PageResult;
import com.qnct.common.Result;
import com.qnct.entity.SysAuditLog;
import com.qnct.entity.SysAuditSnapshot;
import com.qnct.mapper.SysAuditLogMapper;
import com.qnct.mapper.SysAuditSnapshotMapper;
import com.qnct.service.HashChainService;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/admin/audit-center")
public class AuditCenterController {

    private final SysAuditLogMapper auditMapper;
    private final SysAuditSnapshotMapper snapshotMapper;
    private final HashChainService hashChain;
    private final ObjectMapper objectMapper;

    public AuditCenterController(SysAuditLogMapper auditMapper, SysAuditSnapshotMapper snapshotMapper,
                                 HashChainService hashChain, ObjectMapper objectMapper) {
        this.auditMapper = auditMapper;
        this.snapshotMapper = snapshotMapper;
        this.hashChain = hashChain;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/logs")
    public Result<PageResult<AuditLogView>> logs(@RequestParam(defaultValue = "1") long page,
                                                 @RequestParam(defaultValue = "10") long size,
                                                 @RequestParam(required = false) String module,
                                                 @RequestParam(required = false) String kw) {
        var query = new LambdaQueryWrapper<SysAuditLog>()
                .eq(module != null && !module.isBlank(), SysAuditLog::getModule, module)
                .and(kw != null && !kw.isBlank(), wrapper -> wrapper
                        .like(SysAuditLog::getUsername, kw).or().like(SysAuditLog::getAction, kw))
                .orderByDesc(SysAuditLog::getOperateTime)
                .orderByDesc(SysAuditLog::getId);
        Page<SysAuditLog> result = auditMapper.selectPage(new Page<>(page, size), query);
        Set<Long> snapshotIds = snapshotIds(result.getRecords());
        List<AuditLogView> views = result.getRecords().stream()
                .map(row -> AuditLogView.from(row, snapshotIds.contains(row.getId())))
                .toList();
        return Result.ok(PageResult.of(views, result.getTotal(), result.getCurrent(), result.getSize()));
    }

    @GetMapping("/changes/{id}")
    public Result<Map<String, Object>> change(@PathVariable Long id) {
        SysAuditLog log = auditMapper.selectById(id);
        if (log == null) throw new BizException(404, "审计日志不存在");

        SysAuditSnapshot snapshot = findSnapshot(id);
        Object before = snapshot == null ? null : parseJson(snapshot.getBeforeJson());
        Object after = snapshot == null ? null : parseJson(snapshot.getAfterJson());
        boolean snapshotAvailable = snapshot != null && (before != null || after != null);
        List<String> changed = snapshot != null && snapshot.getChangedFields() != null
                && !snapshot.getChangedFields().isBlank()
                ? Arrays.stream(snapshot.getChangedFields().split(",")).map(String::trim)
                    .filter(item -> !item.isBlank()).toList()
                : changedFields(before, after);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", log.getId());
        out.put("module", log.getModule());
        out.put("action", log.getAction());
        out.put("operator", log.getRealName() == null || log.getRealName().isBlank()
                ? log.getUsername() : log.getRealName());
        out.put("time", log.getOperateTime());
        out.put("requestParams", log.getRequestParams());
        out.put("result", log.getResult());
        out.put("responseStatus", log.getResponseStatus());
        out.put("resourceType", snapshot == null ? log.getResourceType() : snapshot.getResourceType());
        out.put("resourceKey", snapshot == null ? null : snapshot.getResourceKey());
        out.put("operation", snapshot == null ? null : snapshot.getOperation());
        out.put("traceId", snapshot == null ? null : snapshot.getTraceId());
        out.put("snapshotAvailable", snapshotAvailable);
        out.put("before", before);
        out.put("after", after);
        out.put("changedFields", changed);
        out.put("hashChainSeq", null);
        if (!snapshotAvailable) {
            out.put("message", "该记录未采集字段级快照（历史日志或非变更类操作）");
        }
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

    private Set<Long> snapshotIds(List<SysAuditLog> records) {
        if (records == null || records.isEmpty()) {
            return Set.of();
        }
        List<Long> ids = records.stream().map(SysAuditLog::getId).filter(Objects::nonNull).toList();
        if (ids.isEmpty()) {
            return Set.of();
        }
        try {
            return snapshotMapper.selectList(new LambdaQueryWrapper<SysAuditSnapshot>()
                            .select(SysAuditSnapshot::getAuditLogId)
                            .in(SysAuditSnapshot::getAuditLogId, ids))
                    .stream().map(SysAuditSnapshot::getAuditLogId).collect(java.util.stream.Collectors.toSet());
        } catch (Exception e) {
            // 快照表尚未迁移时仍保证日志列表可用
            return Set.of();
        }
    }

    private SysAuditSnapshot findSnapshot(Long auditLogId) {
        try {
            return snapshotMapper.selectOne(new LambdaQueryWrapper<SysAuditSnapshot>()
                    .eq(SysAuditSnapshot::getAuditLogId, auditLogId)
                    .last("limit 1"));
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 历史日志的 result 是 SUCCESS/FAIL，不是 JSON；这里只解析快照表的 JSON，
     * 解析失败返回 null，由上层降级为“无快照”，绝不抛 500。
     */
    private Object parseJson(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(value, Object.class);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    private List<String> changedFields(Object before, Object after) {
        if (!(before instanceof Map<?, ?> left) || !(after instanceof Map<?, ?> right)) return List.of();
        Set<String> keys = new HashSet<>();
        left.keySet().forEach(key -> keys.add(String.valueOf(key)));
        right.keySet().forEach(key -> keys.add(String.valueOf(key)));
        return keys.stream().filter(key -> !Objects.equals(left.get(key), right.get(key))).sorted().toList();
    }

    /** 日志列表视图：显式带 hasSnapshot，前端可标记“有快照/无快照”。 */
    public record AuditLogView(
            Long id,
            Long userId,
            String username,
            String realName,
            Long orgId,
            String module,
            String action,
            String resourceType,
            Long resourceId,
            String method,
            String url,
            String ip,
            String userAgent,
            String requestParams,
            Integer responseStatus,
            String result,
            Integer durationMs,
            LocalDateTime operateTime,
            boolean hasSnapshot) {

        static AuditLogView from(SysAuditLog row, boolean hasSnapshot) {
            return new AuditLogView(row.getId(), row.getUserId(), row.getUsername(), row.getRealName(),
                    row.getOrgId(), row.getModule(), row.getAction(), row.getResourceType(),
                    row.getResourceId(), row.getMethod(), row.getUrl(), row.getIp(), row.getUserAgent(),
                    row.getRequestParams(), row.getResponseStatus(), row.getResult(), row.getDurationMs(),
                    row.getOperateTime(), hasSnapshot);
        }
    }
}
