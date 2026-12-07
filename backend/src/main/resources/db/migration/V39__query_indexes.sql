-- V39：审计/大屏查询索引
-- sys_audit_log 默认按 operate_time DESC, id DESC 分页排序，补复合索引避免全表 filesort；
-- ent_activity_data 大屏年份查询改为 period 范围条件，补 period 索引使范围扫描生效。
ALTER TABLE `sys_audit_log` ADD KEY `idx_audit_operate_time` (`operate_time`, `id`);
ALTER TABLE `ent_activity_data` ADD KEY `idx_act_period` (`period`);
