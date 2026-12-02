-- ============================================================================
-- Flyway Migration: V15__coal_threshold_seed
-- 日期: 2026-12-02
-- 目的: 商品煤质量阈值配置化（McoalComplianceService 读取 dict，无配置时用国标默认值）
--   默认值：灰分 ≤30%、硫分 ≤1.0%、低位发热量 ≥18 MJ/kg（水分无国标，按贸易惯例 15%）
--   注：dictNumber 按 dict_code 精确读取，因此每个阈值单独建一个字典码。
-- ============================================================================

INSERT INTO `sys_dict_type` (`dict_code`,`dict_name`,`remark`)
SELECT 'COAL_NCV_MIN','商品煤阈值·低位发热量下限','单位 MJ/kg（= GJ/t），默认 18.0'
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_type` WHERE `dict_code`='COAL_NCV_MIN');

INSERT INTO `sys_dict_type` (`dict_code`,`dict_name`,`remark`)
SELECT 'COAL_ASH_MAX','商品煤阈值·灰分上限','单位 %，默认 30（600km 以上运距应按 25 执行）'
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_type` WHERE `dict_code`='COAL_ASH_MAX');

INSERT INTO `sys_dict_type` (`dict_code`,`dict_name`,`remark`)
SELECT 'COAL_SULFUR_MAX','商品煤阈值·全硫上限','单位 %，默认 1.0（高硫煤按 1.5 另行审批）'
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_type` WHERE `dict_code`='COAL_SULFUR_MAX');

INSERT INTO `sys_dict_type` (`dict_code`,`dict_name`,`remark`)
SELECT 'COAL_MOISTURE_MAX','商品煤阈值·水分上限','单位 %，无国标，按贸易惯例 15'
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_type` WHERE `dict_code`='COAL_MOISTURE_MAX');

INSERT INTO `sys_dict_item` (`dict_code`,`item_label`,`item_value`,`sort`,`enabled`)
SELECT 'COAL_NCV_MIN','低位发热量下限(MJ/kg)','18.0',1,1
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_item` WHERE `dict_code`='COAL_NCV_MIN' AND `enabled`=1);

INSERT INTO `sys_dict_item` (`dict_code`,`item_label`,`item_value`,`sort`,`enabled`)
SELECT 'COAL_ASH_MAX','灰分上限(%)','30.0',1,1
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_item` WHERE `dict_code`='COAL_ASH_MAX' AND `enabled`=1);

INSERT INTO `sys_dict_item` (`dict_code`,`item_label`,`item_value`,`sort`,`enabled`)
SELECT 'COAL_SULFUR_MAX','全硫上限(%)','1.0',1,1
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_item` WHERE `dict_code`='COAL_SULFUR_MAX' AND `enabled`=1);

INSERT INTO `sys_dict_item` (`dict_code`,`item_label`,`item_value`,`sort`,`enabled`)
SELECT 'COAL_MOISTURE_MAX','水分上限(%)','15.0',1,1
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_item` WHERE `dict_code`='COAL_MOISTURE_MAX' AND `enabled`=1);
