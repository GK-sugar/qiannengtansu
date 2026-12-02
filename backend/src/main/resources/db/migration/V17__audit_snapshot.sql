-- ============================================================================
-- Flyway Migration: V17__audit_snapshot
-- 日期: 2026-12-02
-- 目的: 全链路审计的字段级变更快照。
--   现有 sys_audit_log.result 的语义是 SUCCESS/FAIL，不是 JSON；
--   修改前/修改后数据单独存放在本表，避免破坏审计日志表的既有语义。
-- ============================================================================

CREATE TABLE IF NOT EXISTS `sys_audit_snapshot` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `audit_log_id`   BIGINT UNSIGNED NOT NULL COMMENT '关联 sys_audit_log.id',
  `resource_type`  VARCHAR(64)  NOT NULL COMMENT '资源类型: SYS_USER/EMISSION_FACTOR/CBAM_CERTIFICATE...',
  `resource_key`   VARCHAR(128) DEFAULT NULL COMMENT '资源业务键: id/passport_no/cert_no...',
  `operation`      VARCHAR(64)  DEFAULT NULL COMMENT 'UPDATE/DELETE/CREATE...',
  `before_json`    MEDIUMTEXT   DEFAULT NULL COMMENT '修改前快照(JSON, 已脱敏)',
  `after_json`     MEDIUMTEXT   DEFAULT NULL COMMENT '修改后快照(JSON, 已脱敏)',
  `changed_fields` VARCHAR(1024) DEFAULT NULL COMMENT '变更字段, 逗号分隔',
  `trace_id`       VARCHAR(64)  DEFAULT NULL COMMENT '请求链路 traceId',
  `create_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_audit_log_id` (`audit_log_id`),
  KEY `idx_audit_snapshot_resource` (`resource_type`,`resource_key`),
  KEY `idx_audit_snapshot_trace` (`trace_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='审计字段级变更快照';
