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
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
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

@Slf4j
@RestController
@RequestMapping("/api/v1/admin/audit-center")
public class AuditCenterController {

    private final SysAuditLogMapper auditMapper;
    private final SysAuditSnapshotMapper snapshotMapper;
    private final HashChainService hashChain;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbc;

    public AuditCenterController(SysAuditLogMapper auditMapper, SysAuditSnapshotMapper snapshotMapper,
                                 HashChainService hashChain, ObjectMapper objectMapper, JdbcTemplate jdbc) {
        this.auditMapper = auditMapper;
        this.snapshotMapper = snapshotMapper;
        this.hashChain = hashChain;
        this.objectMapper = objectMapper;
        this.jdbc = jdbc;
    }

    @GetMapping("/logs")
    public Result<PageResult<AuditLogView>> logs(@RequestParam(defaultValue = "1") long page,
                                                 @RequestParam(defaultValue = "10") long size,
                                                 @RequestParam(required = false) String module,
                                                 @RequestParam(required = false) String kw) {
        if (page < 1) throw new BizException(400, "page 必须大于等于 1");
        if (size < 1) throw new BizException(400, "size 必须大于等于 1");
        if (size > 100) throw new BizException(400, "size 不能超过 100");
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
        out.put("hashChainSeq", resolveHashChainSeq(snapshot, before, after));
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

    /** 审计记录关联链块：优先取快照内的 hash_chain_seq，再按业务编号/护照申请回查真实链块。 */
    private Long resolveHashChainSeq(SysAuditSnapshot snapshot, Object before, Object after) {
        Long seq = chainSeqFromSnapshot(after);
        if (seq == null) {
            seq = chainSeqFromSnapshot(before);
        }
        if (seq != null || snapshot == null || snapshot.getResourceKey() == null
                || snapshot.getResourceKey().isBlank()) {
            return seq;
        }
        seq = queryChainSeq("SELECT MAX(block_seq) FROM sys_hash_chain WHERE biz_no = ?",
                snapshot.getResourceKey());
        if (seq == null && "PASSPORT_APPLICATION".equals(snapshot.getResourceType())) {
            seq = queryChainSeq("""
                    SELECT MAX(h.block_seq) FROM sys_hash_chain h
                    JOIN carbon_passport cp ON cp.id = h.biz_id
                    JOIN passport_application pa ON pa.id = cp.application_id
                    WHERE h.biz_type = 'PASSPORT' AND pa.application_no = ?
                    """, snapshot.getResourceKey());
        }
        return seq;
    }

    private Long chainSeqFromSnapshot(Object value) {
        if (!(value instanceof Map<?, ?> map)) {
            return null;
        }
        Object raw = map.containsKey("hash_chain_seq") ? map.get("hash_chain_seq") : map.get("hashChainSeq");
        if (raw instanceof Number number) {
            return number.longValue();
        }
        if (raw == null || String.valueOf(raw).isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(String.valueOf(raw));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Long queryChainSeq(String sql, String key) {
        try {
            List<Long> seqs = jdbc.queryForList(sql, Long.class, key);
            return seqs.isEmpty() ? null : seqs.get(0);
        } catch (Exception e) {
            log.warn("审计记录关联链块查询失败 key={}: {}", key, e.getMessage());
            return null;
        }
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
