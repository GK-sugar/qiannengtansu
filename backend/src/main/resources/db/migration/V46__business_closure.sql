-- ============================================================
-- ISSUE-39：核心业务闭环补齐
--   1) EPD 核查通过后签发证书：记录证书文件、文件哈希与签发人/时间；
--   2) CBAM 企业申报提交 → 国家级审核：记录提交、审核、回执文件字段；
--   3) 修正 EPD 状态注释，补上 REJECTED 状态（代码已使用）。
-- ============================================================

ALTER TABLE `ent_product_footprint`
  ADD COLUMN `epd_file_id`     BIGINT UNSIGNED DEFAULT NULL COMMENT 'EPD 证书文件id(sys_file)' AFTER `epd_status`,
  ADD COLUMN `epd_verify_hash` CHAR(64)        DEFAULT NULL COMMENT 'EPD 证书文件 SHA-256' AFTER `epd_file_id`,
  ADD COLUMN `epd_issue_by`    BIGINT UNSIGNED DEFAULT NULL COMMENT 'EPD 证书签发人id' AFTER `epd_verify_hash`,
  ADD COLUMN `epd_issue_time`  DATETIME        DEFAULT NULL COMMENT 'EPD 证书签发时间' AFTER `epd_issue_by`;

ALTER TABLE `ent_product_footprint`
  MODIFY COLUMN `epd_status` VARCHAR(16) NOT NULL DEFAULT 'NONE'
  COMMENT 'NONE未声明/DECLARED待核查/VERIFIED已核查/REJECTED已驳回';

ALTER TABLE `ent_cbam_declaration`
  ADD COLUMN `submit_time`      DATETIME     DEFAULT NULL COMMENT '企业提交时间' AFTER `status`,
  ADD COLUMN `review_by`        BIGINT UNSIGNED DEFAULT NULL COMMENT '审核人id' AFTER `submit_time`,
  ADD COLUMN `review_time`      DATETIME     DEFAULT NULL COMMENT '审核时间' AFTER `review_by`,
  ADD COLUMN `review_comment`   VARCHAR(500) DEFAULT NULL COMMENT '审核意见/驳回原因' AFTER `review_time`,
  ADD COLUMN `receipt_file_id`  BIGINT UNSIGNED DEFAULT NULL COMMENT '受理回执文件id(sys_file)' AFTER `review_comment`,
  ADD COLUMN `receipt_hash`     CHAR(64)     DEFAULT NULL COMMENT '受理回执文件 SHA-256' AFTER `receipt_file_id`;

ALTER TABLE `ent_cbam_declaration`
  MODIFY COLUMN `status` VARCHAR(16) NOT NULL DEFAULT 'DRAFT'
  COMMENT 'DRAFT草稿/SUBMITTED已提交/ACCEPTED已受理/REJECTED已驳回';
