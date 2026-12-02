-- ============================================================================
-- Flyway Migration: V13__epd_verification
-- 日期: 2026-12-02
-- 目的: EPD 核查闭环 — 在 gov_verification_finding 上增加 finding_type 列以支持 EPD_ISSUANCE 场景
-- ============================================================================

-- 增加 finding_type 列，让 CAP 整改流程能区分 EPD 整改、普通核查、抽样计划等不同来源
SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'gov_verification_finding' AND COLUMN_NAME = 'finding_type');
SET @sql := IF(@col_exists = 0,
  'ALTER TABLE gov_verification_finding ADD COLUMN finding_type VARCHAR(32) DEFAULT ''FINDING'' COMMENT ''发现项类型: FINDING/EPD_ISSUANCE/CAP/SAMPLING/STATEMENT'' AFTER category',
  'SELECT ''finding_type already exists''');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
