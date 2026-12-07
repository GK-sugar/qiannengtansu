-- ============================================================================
-- Flyway Migration: V49__cbam_cert_sequence
-- 目的: 修复 issue #28 —— CBAM 证书并发签发编号冲突（Duplicate entry uk_cert_no）
--
-- 原因：原实现锁企业行后用 SELECT MAX(cert_no)+1 分配流水，但该查询是
--       一致性读；REPEATABLE READ 下第二个事务仍看到旧快照，算出相同编号，
--       唯一键兜底后抛 500。
-- 方案：按 (年度#企业号) 建独立序列行，事务内 SELECT ... FOR UPDATE 串行分配。
-- 历史编号在首次为某个 seq_key 建行时以 MAX(流水)+1 初始化，保证不撞已有证书。
-- ============================================================================

CREATE TABLE IF NOT EXISTS `cbam_cert_sequence` (
  `seq_key`     VARCHAR(64) NOT NULL COMMENT '年度-企业号（如 2026-001001）',
  `next_seq`    BIGINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '下一个可用流水号',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`seq_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='CBAM 证书流水号分配表';
