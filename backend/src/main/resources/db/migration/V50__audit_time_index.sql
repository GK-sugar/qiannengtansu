-- V50：审计查询索引（issue #45）
--
-- 背景：V39__query_indexes.sql 已创建 idx_audit_operate_time(operate_time, id)。
-- 本迁移只做幂等兜底：索引缺失时才补建，避免空库/历史库执行 ADD INDEX 时报
-- "Duplicate key name 'idx_audit_operate_time'"。
SET @idx_exists := (
  SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE table_schema = DATABASE()
    AND table_name = 'sys_audit_log'
    AND index_name = 'idx_audit_operate_time'
);
SET @ddl := IF(@idx_exists = 0,
  'ALTER TABLE `sys_audit_log` ADD INDEX `idx_audit_operate_time` (`operate_time`, `id`)',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
