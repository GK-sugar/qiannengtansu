-- ============================================================================
-- Flyway Migration: V9__hash_chain_payload_text
-- 日期: 2026-12-02
-- 目的: 修复哈希链指纹与存储文本不一致问题：
--   sys_hash_chain.payload_json 原为 MySQL JSON 类型，MySQL 落库时会重新规范化
--   （键按长度/字典序重排、空格格式变化），而应用是对写入前的字符串计算 SHA-256，
--   导致「写入时算的 data_hash」与「读出后重算的 nowHash」永远不一致，
--   即新上链的所有区块都会验链失败。
--   改为 LONGTEXT 保存原始字节，应用写什么就存什么，指纹可复现。
-- 注意: 请勿再改回 JSON / TEXT 以外的会做规范化处理的类型。
-- ============================================================================

ALTER TABLE `sys_hash_chain`
  MODIFY COLUMN `payload_json` LONGTEXT COMMENT '存证载荷（LONGTEXT 保字节稳定，勿改回 JSON 类型）';
