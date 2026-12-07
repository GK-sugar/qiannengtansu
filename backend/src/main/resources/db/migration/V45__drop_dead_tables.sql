-- V45：清理无业务接线的空壳表（issue #54）
-- ent_facility / sc_supplier_contract / ent_rectify_budget / sys_server_metric
-- 均只有种子数据、无 Java/前端读写；删除以消除“看起来已实现”的误导。
-- 需要时按正式功能需求以新迁移重建并同时提交读写接口。
DROP TABLE IF EXISTS `ent_rectify_budget`;
DROP TABLE IF EXISTS `ent_facility`;
DROP TABLE IF EXISTS `sc_supplier_contract`;
DROP TABLE IF EXISTS `sys_server_metric`;
