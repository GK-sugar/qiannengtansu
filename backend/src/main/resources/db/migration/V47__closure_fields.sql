-- V47：业务闭环字段
-- 1) 绿色金融：银行审批意见与批复额度，审批通过后回写 fin_credit_profile.credit_quota
-- 2) 整改闭环：闭环确认人与时间、意见
-- 3) 核查归档：归档文件与归档时间（文件落 sys_file 并写哈希链）
-- 仅扩列，不新增表，表总数保持 65。

ALTER TABLE `fin_credit_apply`
  ADD COLUMN `approved_quota` DECIMAL(16,2) DEFAULT NULL COMMENT '批复额度(万元)' AFTER `apply_quota`,
  ADD COLUMN `review_by` BIGINT UNSIGNED DEFAULT NULL COMMENT '审批人id' AFTER `remark`,
  ADD COLUMN `review_time` DATETIME DEFAULT NULL COMMENT '审批时间' AFTER `review_by`,
  ADD COLUMN `review_comment` VARCHAR(500) DEFAULT NULL COMMENT '审批意见' AFTER `review_time`;

ALTER TABLE `ent_rectify_issue`
  ADD COLUMN `close_by` BIGINT UNSIGNED DEFAULT NULL COMMENT '闭环确认人id' AFTER `submit_time`,
  ADD COLUMN `close_time` DATETIME DEFAULT NULL COMMENT '闭环时间' AFTER `close_by`,
  ADD COLUMN `close_comment` VARCHAR(500) DEFAULT NULL COMMENT '闭环意见' AFTER `close_time`;

ALTER TABLE `gov_inspection_task`
  ADD COLUMN `archive_file_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '归档文件id(sys_file)' AFTER `finish_time`,
  ADD COLUMN `archive_time` DATETIME DEFAULT NULL COMMENT '归档时间' AFTER `archive_file_id`;

ALTER TABLE `carbon_passport`
  MODIFY COLUMN `passport_file_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '护照文件id(html/png/pdf)';
