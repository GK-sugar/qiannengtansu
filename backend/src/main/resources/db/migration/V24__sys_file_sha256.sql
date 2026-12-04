-- ============================================================================
-- sys_file 增加 SHA-256 摘要
-- 目的：CBAM 证书文件 SHA-256 可落库，与哈希链 payload、公开验真 verify_hash
--       形成四值一致的锚点。
-- 说明：V1 中 sys_file 仅记录 md5；此处新增 sha256，不改已执行迁移。
-- ============================================================================

ALTER TABLE `sys_file`
  ADD COLUMN `sha256` CHAR(64) DEFAULT NULL COMMENT 'SHA-256 摘要' AFTER `md5`,
  ADD KEY `idx_file_sha256` (`sha256`);
