package com.qnct.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.entity.SysAuditLog;
import com.qnct.entity.SysAuditSnapshot;
import com.qnct.mapper.SysAuditLogMapper;
import com.qnct.mapper.SysAuditSnapshotMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 审计快照查询、diff 与落库。
 */
@Slf4j
@Component
public class AuditLogWriter {

    private final JdbcTemplate jdbc;
    private final SysAuditLogMapper logMapper;
    private final SysAuditSnapshotMapper snapshotMapper;
    private final ObjectMapper objectMapper;
    private final AuditPayloadSanitizer sanitizer;

    public AuditLogWriter(JdbcTemplate jdbc, SysAuditLogMapper logMapper,
                          SysAuditSnapshotMapper snapshotMapper, ObjectMapper objectMapper,
                          AuditPayloadSanitizer sanitizer) {
        this.jdbc = jdbc;
        this.logMapper = logMapper;
        this.snapshotMapper = snapshotMapper;
        this.objectMapper = objectMapper;
        this.sanitizer = sanitizer;
    }

    /**
     * 按规则读取资源快照；不存在或表/字段不可用时返回 null，不抛异常。
     */
    public Map<String, Object> load(AuditSnapshotRule rule, String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        try {
            List<Map<String, Object>> rows;
            if (rule.aggregateSql() != null && !rule.aggregateSql().isBlank()) {
                rows = jdbc.queryForList(rule.aggregateSql(), key);
            } else if (rule.table() != null && rule.selectColumns() != null) {
                String sql = "SELECT " + rule.selectColumns() + " FROM " + rule.table()
                        + " WHERE " + rule.idColumn() + " = ?"
                        + (rule.extraWhere() == null || rule.extraWhere().isBlank() ? "" : " AND " + rule.extraWhere())
                        + " LIMIT 1";
                rows = jdbc.queryForList(sql, key);
            } else {
                return null;
            }
            if (rows == null || rows.isEmpty()) {
                return null;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> row = (Map<String, Object>) rows.get(0);
            return row;
        } catch (Exception e) {
            log.warn("审计快照查询失败 rule={} key={}: {}", rule.resourceType(), key, e.getMessage());
            return null;
        }
    }

    public List<String> changedFields(Object before, Object after) {
        Map<?, ?> left = before instanceof Map<?, ?> map ? map : null;
        Map<?, ?> right = after instanceof Map<?, ?> map ? map : null;
        if (left == null && right == null) {
            return List.of();
        }
        Set<String> keys = new LinkedHashSet<>();
        if (left != null) {
            left.keySet().forEach(key -> keys.add(String.valueOf(key)));
        }
        if (right != null) {
            right.keySet().forEach(key -> keys.add(String.valueOf(key)));
        }
        return keys.stream()
                .filter(key -> !valueEquals(left == null ? null : left.get(key), right == null ? null : right.get(key)))
                .sorted()
                .toList();
    }

    private boolean valueEquals(Object left, Object right) {
        if (Objects.equals(left, right)) {
            return true;
        }
        try {
            return Objects.equals(objectMapper.writeValueAsString(left), objectMapper.writeValueAsString(right));
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 先写审计日志，再写快照；快照失败不影响日志。
     */
    public void persist(SysAuditLog logRow, SysAuditSnapshot snapshot) {
        logMapper.insert(logRow);
        if (snapshot == null) {
            return;
        }
        snapshot.setAuditLogId(logRow.getId());
        try {
            snapshotMapper.insert(snapshot);
        } catch (Exception e) {
            log.warn("审计快照写入失败 auditLogId={}: {}", logRow.getId(), e.getMessage());
        }
    }
}
