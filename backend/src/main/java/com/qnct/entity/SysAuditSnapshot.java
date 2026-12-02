package com.qnct.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审计字段级变更快照：一条 sys_audit_log 最多对应一条。
 * before/after 均为脱敏后的 JSON 文本，不使用 MySQL JSON 类型以避免键序规范化。
 */
@Data
@TableName("sys_audit_snapshot")
public class SysAuditSnapshot {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long auditLogId;
    private String resourceType;
    private String resourceKey;
    private String operation;
    private String beforeJson;
    private String afterJson;
    private String changedFields;
    private String traceId;
    private LocalDateTime createTime;
}
