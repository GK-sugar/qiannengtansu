-- V49：审计查询索引（issue #45）
-- sys_audit_log 现有 idx_audit_user(module) 前缀索引，按 operate_time 排序且无用户/模块过滤时仍全表 + filesort。
-- 新增独立 operate_time 索引；大屏/能效的 LEFT(period,4) 已改为 MAX(period) 走 idx_act_org_period。
ALTER TABLE `sys_audit_log`
  ADD INDEX `idx_audit_operate_time` (`operate_time`);
