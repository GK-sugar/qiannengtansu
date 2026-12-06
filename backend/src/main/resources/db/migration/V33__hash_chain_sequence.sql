-- ============================================================================
-- Flyway Migration: V33__hash_chain_sequence
-- 目的: 修复 issue #21 —— 哈希链并发写入冲突
--
-- 使用单行序列表串行分配 block_seq，避免：
--   - Redis 锁与 JVM synchronized 双路径同时执行；
--   - 并发重试时普通 SELECT 看不到其他事务已提交的最大序号；
--   - uk_chain_seq 冲突导致 500。
-- ============================================================================

CREATE TABLE IF NOT EXISTS `sys_chain_sequence` (
  `id`        TINYINT UNSIGNED NOT NULL COMMENT '固定为 1，单行序列',
  `next_seq`  BIGINT UNSIGNED NOT NULL COMMENT '下一个可用区块序号',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='哈希链序号分配表';

INSERT IGNORE INTO `sys_chain_sequence` (`id`, `next_seq`) VALUES (1, 1);

UPDATE `sys_chain_sequence`
SET `next_seq` = (SELECT COALESCE(MAX(`block_seq`), 0) + 1 FROM `sys_hash_chain`)
WHERE `id` = 1;
