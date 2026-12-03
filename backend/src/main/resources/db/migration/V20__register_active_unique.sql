-- ============================================================================
-- 注册审批状态机并发兜底：同一 username / org_code 只允许一条活动申请。
--
-- 迁移前请先在目标库执行以下预检；若有重复，先人工处理，不能自动删业务数据：
--   SELECT username, COUNT(*) FROM sys_register_apply
--    WHERE status IN ('PENDING_PROVINCE','PENDING_NATIONAL')
--    GROUP BY username HAVING COUNT(*) > 1;
--   SELECT org_code, COUNT(*) FROM sys_register_apply
--    WHERE status IN ('PENDING_PROVINCE','PENDING_NATIONAL') AND org_code IS NOT NULL
--    GROUP BY org_code HAVING COUNT(*) > 1;
--
-- MySQL 唯一索引允许多个 NULL，因此 APPROVED / REJECTED 历史单不受影响，
-- 只有 PENDING_PROVINCE / PENDING_NATIONAL 的活动单参与唯一约束。
-- ============================================================================

ALTER TABLE `sys_register_apply`
  ADD COLUMN `active_username` VARCHAR(64)
    GENERATED ALWAYS AS (
      CASE WHEN `status` IN ('PENDING_PROVINCE','PENDING_NATIONAL') THEN `username` END
    ) STORED COMMENT '活动申请登录账号唯一键，非活动状态为 NULL',
  ADD COLUMN `active_org_code` VARCHAR(64)
    GENERATED ALWAYS AS (
      CASE WHEN `status` IN ('PENDING_PROVINCE','PENDING_NATIONAL') THEN `org_code` END
    ) STORED COMMENT '活动申请机构信用代码唯一键，非活动状态为 NULL',
  ADD UNIQUE KEY `uk_reg_active_username` (`active_username`),
  ADD UNIQUE KEY `uk_reg_active_org_code` (`active_org_code`);
