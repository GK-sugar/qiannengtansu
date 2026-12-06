-- ============================================================================
-- Flyway Migration: V31__finding_org_scope
-- 日期: 2026-12-06
-- 目的: EPD 审批/驳回生成的发现项 task_id 为 NULL，市州数据范围无法按任务归属过滤。
--       为 gov_verification_finding 增加 org_id 作为统一数据范围锚点，并回填历史数据。
-- ============================================================================

SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'gov_verification_finding' AND COLUMN_NAME = 'org_id');
SET @sql := IF(@col_exists = 0,
  'ALTER TABLE gov_verification_finding ADD COLUMN org_id BIGINT UNSIGNED DEFAULT NULL COMMENT ''数据范围组织id（无任务的EPD发现项用于市州隔离）'' AFTER task_id',
  'SELECT ''org_id already exists''');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx_exists := (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'gov_verification_finding' AND INDEX_NAME = 'idx_finding_org');
SET @sql := IF(@idx_exists = 0,
  'ALTER TABLE gov_verification_finding ADD INDEX idx_finding_org (org_id)',
  'SELECT ''idx_finding_org already exists''');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 任务类发现项：按任务归属回填
UPDATE gov_verification_finding f
JOIN gov_inspection_task t ON t.id = f.task_id
SET f.org_id = t.org_id
WHERE f.org_id IS NULL AND f.task_id IS NOT NULL;

-- EPD/无任务发现项：按企业名匹配回填（同名取最小 id，保证结果稳定）
UPDATE gov_verification_finding f
SET f.org_id = (SELECT MIN(o.id) FROM sys_org o WHERE o.name = f.ent_name AND o.deleted = 0)
WHERE f.org_id IS NULL AND f.task_id IS NULL AND f.ent_name IS NOT NULL;
