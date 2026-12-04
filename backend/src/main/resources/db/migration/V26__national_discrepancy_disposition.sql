-- ============================================================================
-- Flyway Migration: V24__national_discrepancy_disposition
-- 目的: 国家级跨国互认异常扫码处置（待处理 → 核查中 → 已处置/已驳回）
-- ============================================================================

ALTER TABLE `nat_mutual_scan`
  ADD COLUMN `disposition_status` VARCHAR(16) NOT NULL DEFAULT 'PENDING'
    COMMENT '处置状态: PENDING待处理/PROCESSING核查中/RESOLVED已处置/REJECTED已驳回/N/A非异常' AFTER `verify_result`,
  ADD COLUMN `handler_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '处置人id' AFTER `disposition_status`,
  ADD COLUMN `handler_name` VARCHAR(64) DEFAULT NULL COMMENT '处置人姓名' AFTER `handler_id`,
  ADD COLUMN `disposition_note` VARCHAR(500) DEFAULT NULL COMMENT '处置意见' AFTER `handler_name`,
  ADD COLUMN `disposition_time` DATETIME DEFAULT NULL COMMENT '处置时间' AFTER `disposition_note`,
  ADD COLUMN `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  ADD KEY `idx_nat_scan_disposition` (`disposition_status`);

UPDATE `nat_mutual_scan`
SET `disposition_status` = 'N/A'
WHERE `verify_result` <> 'DISCREPANCY';
