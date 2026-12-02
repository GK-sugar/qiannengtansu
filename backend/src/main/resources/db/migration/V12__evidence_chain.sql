-- ============================================================================
-- Flyway Migration: V12__evidence_chain
-- 日期: 2026-12-02
-- 目的: 证据链 FR-12 — 业务→发票/磅单/运单/化验单/照片 逐条关联
-- ============================================================================

CREATE TABLE IF NOT EXISTS `ent_evidence_chain` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `biz_type` varchar(32) NOT NULL COMMENT '业务类型：REPORT/PASSPORT/DECLARATION/CALC',
  `biz_id` bigint unsigned NOT NULL COMMENT '业务主表id',
  `evidence_type` varchar(32) NOT NULL COMMENT '证据类型：INVOICE/WEIGHT_TICKET/TRANSPORT/REPORT_PHOTO/LAB_REPORT/OTHER',
  `file_id` bigint unsigned DEFAULT NULL COMMENT '关联sys_file',
  `lab_report_id` bigint unsigned DEFAULT NULL COMMENT '关联lab_report',
  `ticket_no` varchar(128) DEFAULT NULL COMMENT '发票号/磅单号/运单号',
  `material_name` varchar(128) DEFAULT NULL COMMENT '物料/产品名称',
  `amount` decimal(18,3) DEFAULT NULL COMMENT '数量/金额',
  `remark` varchar(255) DEFAULT NULL,
  `sort` int NOT NULL DEFAULT 0,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `org_id` bigint unsigned NOT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_biz` (`biz_type`,`biz_id`),
  KEY `idx_file` (`file_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='证据链：业务→发票/磅单/运单/化验单/照片逐条关联';
