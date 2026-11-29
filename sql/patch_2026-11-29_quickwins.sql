-- ============================================================================
-- 黔能碳溯 · Quick Wins 补丁（2026-11-29）
-- 对应《功能差距清单》§6.2：
--   1) CBAM/EUA 价格与因子联动
--   2) 核算方法学枚举补全
--   3) 因子年度/地域口径（factor_year / geo_scope）
--   4) 煤质限值 / GB 21522 阈值 / CBAM 因子年度表 字典
-- 适用：已初始化的存量库（新库直接执行 init.sql 即可，无需本补丁）
-- 幂等：可重复执行
-- ============================================================================

-- ---------- 3. 因子年度 / 地域口径字段 ----------
DROP PROCEDURE IF EXISTS `qnct_add_col`;
DELIMITER $$
CREATE PROCEDURE `qnct_add_col`(IN p_table VARCHAR(64), IN p_col VARCHAR(64), IN p_ddl VARCHAR(600))
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = p_table AND COLUMN_NAME = p_col
  ) THEN
    SET @ddl = CONCAT('ALTER TABLE `', p_table, '` ADD COLUMN ', p_ddl);
    PREPARE stmt FROM @ddl;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
  END IF;
END$$
DELIMITER ;

CALL `qnct_add_col`('emission_factor', 'factor_year', '`factor_year` INT DEFAULT NULL COMMENT ''因子发布年度（全国/省级口径按年更新）''');
CALL `qnct_add_col`('emission_factor', 'geo_scope', '`geo_scope` VARCHAR(32) DEFAULT NULL COMMENT ''地域口径: NATIONAL/PROVINCE_GZ/REGIONAL/CBAM_DEFAULT''');
DROP PROCEDURE IF EXISTS `qnct_add_col`;

-- 全国电网因子（2022 年口径 0.5366 kgCO2e/kWh = 5366 kgCO2e/万kWh）
UPDATE `emission_factor`
SET `factor_code` = 'EF-ELEC-CN-2022',
    `factor_name` = '全国电网平均供电排放因子（2022）',
    `factor_value` = 5366.000000,
    `source_org` = '生态环境部《2022 年电力二氧化碳排放因子》',
    `factor_year` = 2022,
    `geo_scope` = 'NATIONAL'
WHERE `id` = 6001;

-- 贵州省电网因子单列（0.5703 kgCO2e/kWh）
INSERT INTO `emission_factor`
  (`id`,`factor_code`,`factor_name`,`category`,`factor_value`,`unit`,`scope`,`factor_year`,`geo_scope`,`version`,`source_org`,`owner_org_id`,`data_scope`,`valid_from`,`valid_to`,`status`,`audit_by`,`audit_time`)
SELECT 6019,'EF-ELEC-GZ-2026','贵州省电网平均供电排放因子（2025 实测）','ENERGY',5703.000000,'kgCO2e/万kWh','2',2025,'PROVINCE_GZ','V1.0','贵州省生态环境厅',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:00:00'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emission_factor` WHERE `id` = 6019);

UPDATE `emission_factor` SET `factor_year` = 2026, `geo_scope` = 'NATIONAL'
WHERE `id` BETWEEN 6002 AND 6016 AND (`factor_year` IS NULL OR `geo_scope` IS NULL);
UPDATE `emission_factor` SET `factor_year` = 2026, `geo_scope` = 'PROVINCE_GZ'
WHERE `id` BETWEEN 6017 AND 6018 AND (`factor_year` IS NULL OR `geo_scope` IS NULL);

-- ---------- 1. CBAM 价格：EUA 参考价 87.27 €/t（2026-11-19） ----------
UPDATE `nat_tariff_rule` SET `tariff_rate` = 87.27 WHERE `tariff_rate` IN (71.50, 71.20, 70.90, 70.80);
UPDATE `nat_tariff_rule`
SET `note` = CONCAT('EUA 参考价 87.27 €/t（2026-11-19）；', IFNULL(`note`, ''))
WHERE `note` NOT LIKE '%87.27%';

-- ---------- 2. 核算方法学枚举 ----------
INSERT INTO `sys_dict_item` (`dict_code`,`item_label`,`item_value`,`sort`,`enabled`)
SELECT 'CALC_METHOD','GB/T 32150 工业企业温室气体核算','GB_T_32150',0,1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_item` WHERE `dict_code`='CALC_METHOD' AND `item_value`='GB_T_32150');
INSERT INTO `sys_dict_item` (`dict_code`,`item_label`,`item_value`,`sort`,`enabled`)
SELECT 'CALC_METHOD','GB/T 32151 行业温室气体核算','GB_T_32151',0,1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_item` WHERE `dict_code`='CALC_METHOD' AND `item_value`='GB_T_32151');
INSERT INTO `sys_dict_item` (`dict_code`,`item_label`,`item_value`,`sort`,`enabled`)
SELECT 'CALC_METHOD','发电设施温室气体排放核算指南','POWER_FACILITY_GUIDE',0,1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_item` WHERE `dict_code`='CALC_METHOD' AND `item_value`='POWER_FACILITY_GUIDE');

-- ---------- 4. 煤质 / GB 21522 / CBAM 年度 字典 ----------
INSERT INTO `sys_dict_type` (`dict_code`,`dict_name`,`remark`)
SELECT 'COAL_QUALITY_LIMIT','商品煤质量限值','GB 34169 / GB/T 31356：灰分、硫分、发热量、汞砷磷氯氟限值（600km 加严）' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_type` WHERE `dict_code`='COAL_QUALITY_LIMIT');
INSERT INTO `sys_dict_type` (`dict_code`,`dict_name`,`remark`)
SELECT 'GB21522_THRESHOLD','煤矿瓦斯排放阈值','GB 21522-2024：浓度>8% 且流量>10 m³/min 禁止排放' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_type` WHERE `dict_code`='GB21522_THRESHOLD');
INSERT INTO `sys_dict_type` (`dict_code`,`dict_name`,`remark`)
SELECT 'CBAM_FACTOR_YEAR','CBAM 因子年度表','2026 年 97.5% → 2034 年 0' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_type` WHERE `dict_code`='CBAM_FACTOR_YEAR');

INSERT INTO `sys_dict_item` (`dict_code`,`item_label`,`item_value`,`sort`,`enabled`)
SELECT 'COAL_QUALITY_LIMIT', t.l, t.v, t.s, 1 FROM (
  SELECT '灰分 Ad：褐煤≤30%，其他≤40%（600 km 以上褐煤≤20%，其他≤30%）' AS l, 'ASH_AD' AS v, 1 AS s UNION ALL
  SELECT '硫分 St,d：褐煤≤1.5%，其他≤3%（600 km 以上褐煤≤1%，其他≤2%）', 'SULFUR_ST', 2 UNION ALL
  SELECT '发热量 Qnet,ar：褐煤≥16.5 MJ/kg，其他≥18 MJ/kg（600 km 以上）', 'LHV_MIN', 3 UNION ALL
  SELECT '汞 Hg ≤ 0.6 μg/g', 'HG_LIMIT', 4 UNION ALL
  SELECT '砷 As ≤ 80 μg/g', 'AS_LIMIT', 5 UNION ALL
  SELECT '磷 P ≤ 0.15%', 'P_LIMIT', 6 UNION ALL
  SELECT '氯 Cl ≤ 0.30%', 'CL_LIMIT', 7 UNION ALL
  SELECT '氟 F ≤ 200 μg/g', 'F_LIMIT', 8
) t
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_item` i WHERE i.`dict_code`='COAL_QUALITY_LIMIT' AND i.`item_value`=t.v);

INSERT INTO `sys_dict_item` (`dict_code`,`item_label`,`item_value`,`sort`,`enabled`)
SELECT 'GB21522_THRESHOLD', t.l, t.v, t.s, 1 FROM (
  SELECT '瓦斯浓度 > 8%' AS l, 'CH4_CONC_GT_8' AS v, 1 AS s UNION ALL
  SELECT '抽采纯量 > 10 m³/min', 'PURE_FLOW_GT_10', 2 UNION ALL
  SELECT '新建矿井执行日 2025-04-01', 'NEW_MINE_DATE', 3 UNION ALL
  SELECT '现有矿井执行日 2027-04-01', 'EXIST_MINE_DATE', 4
) t
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_item` i WHERE i.`dict_code`='GB21522_THRESHOLD' AND i.`item_value`=t.v);

INSERT INTO `sys_dict_item` (`dict_code`,`item_label`,`item_value`,`sort`,`enabled`)
SELECT 'CBAM_FACTOR_YEAR', t.l, t.v, t.s, 1 FROM (
  SELECT '2026 年 CBAM 因子 97.5%' AS l, 'CBAM_2026' AS v, 1 AS s UNION ALL
  SELECT '2027 年 CBAM 因子 95.0%', 'CBAM_2027', 2 UNION ALL
  SELECT '2028 年 CBAM 因子 90.0%', 'CBAM_2028', 3 UNION ALL
  SELECT '2029 年 CBAM 因子 77.5%', 'CBAM_2029', 4 UNION ALL
  SELECT '2030 年 CBAM 因子 51.5%', 'CBAM_2030', 5 UNION ALL
  SELECT '2031 年 CBAM 因子 39.0%', 'CBAM_2031', 6 UNION ALL
  SELECT '2032 年 CBAM 因子 26.5%', 'CBAM_2032', 7 UNION ALL
  SELECT '2033 年 CBAM 因子 14.0%', 'CBAM_2033', 8 UNION ALL
  SELECT '2034 年 CBAM 因子 0%', 'CBAM_2034', 9
) t
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_item` i WHERE i.`dict_code`='CBAM_FACTOR_YEAR' AND i.`item_value`=t.v);

-- 修正旧库中 2030 年错误值 48.5%
UPDATE `sys_dict_item` SET `item_label`='2030 年 CBAM 因子 51.5%'
WHERE `dict_code`='CBAM_FACTOR_YEAR' AND `item_value`='CBAM_2030';

-- 完成
SELECT 'quickwins patch applied' AS result;
