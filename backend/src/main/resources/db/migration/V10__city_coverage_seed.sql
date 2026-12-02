-- ============================================================================
-- Flyway Migration: V10__city_coverage_seed
-- 日期: 2026-12-02
-- 目的: 补齐省厅大屏市州热力覆盖：安顺市 / 黔西南州 / 黔东南州 / 黔南州
--   现状：安顺(1012)、黔南(1015) 有企业但无活动数据；黔西南、黔东南无企业。
--   本迁移新增 2 家演示企业，并为 4 个市州补 2025/2026 月度活动数据（真实因子表）。
-- 说明：全部为演示业务数据，可被 sql/cleanup_demo_data.sql 清除（企业主体保留）。
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1) 黔西南州、黔东南州演示企业（org_code 幂等）
-- ----------------------------------------------------------------------------
INSERT INTO `sys_org` (`org_type`,`name`,`short_name`,`org_code`,`parent_id`,`province`,`city`,`district`,`address`,
                       `industry_code`,`industry_type`,`legal_person`,`contact_name`,`contact_phone`,`status`,`deleted`)
SELECT 'ENTERPRISE','黔西南州金州电力有限公司','金州电力','91522300MA00000016',0,'贵州省','黔西南州','兴义市',
       '兴义市清水河循环经济工业园区','D4411','火力发电','李建国','王海','0859-0000000','ENABLED',0
WHERE NOT EXISTS (SELECT 1 FROM `sys_org` WHERE `org_code`='91522300MA00000016');

INSERT INTO `sys_org` (`org_type`,`name`,`short_name`,`org_code`,`parent_id`,`province`,`city`,`district`,`address`,
                       `industry_code`,`industry_type`,`legal_person`,`contact_name`,`contact_phone`,`status`,`deleted`)
SELECT 'ENTERPRISE','黔东南州凯里建材有限公司','凯里建材','91522600MA00000017',0,'贵州省','黔东南州','凯里市',
       '凯里市炉碧经济开发区','C3011','水泥制造','杨贵明','刘芳','0855-0000000','ENABLED',0
WHERE NOT EXISTS (SELECT 1 FROM `sys_org` WHERE `org_code`='91522600MA00000017');

-- ----------------------------------------------------------------------------
-- 2) 2026 年度月度活动数据（factor_id/factor_value 取自 emission_factor 现行值）
--    安顺：外购电力 + 电解铝工艺 + 柴油          ≈ 60,100 tCO2e/年
--    黔西南：原煤 + 外购电力 + 柴油（火电）       ≈ 94,900 tCO2e/年
--    黔东南：水泥熟料烧成 + 原煤 + 外购电力 + 柴油 ≈ 55,800 tCO2e/年
--    黔南：原煤 + 磷酸 + 外购电力 + 柴油（磷化工） ≈ 71,800 tCO2e/年
-- ----------------------------------------------------------------------------

-- 安顺 · 黔中某铝业（1012）：外购电力 667 万kWh/月
INSERT INTO `ent_activity_data` (`org_id`,`period_type`,`period`,`activity_type`,`activity_name`,`quantity`,`unit`,
                                 `data_source`,`factor_id`,`factor_value`,`gwp`,`emission_co2e`,`scope`,`data_status`,`create_time`,`deleted`)
SELECT o.id,'MONTH',CONCAT('2026-',m.mm),'ENERGY','电力（外购）',667.000000,'万kWh','METER',6019,5703.000000,NULL,
       ROUND(667*5703,6),'2','CONFIRMED',CONCAT('2026-',m.mm,'-05 09:00:00'),0
FROM `sys_org` o JOIN (SELECT '01' mm UNION ALL SELECT '02' UNION ALL SELECT '03' UNION ALL SELECT '04' UNION ALL
                       SELECT '05' UNION ALL SELECT '06' UNION ALL SELECT '07' UNION ALL SELECT '08' UNION ALL
                       SELECT '09' UNION ALL SELECT '10' UNION ALL SELECT '11' UNION ALL SELECT '12') m
WHERE o.org_code='91520400MA00000012'
  AND NOT EXISTS (SELECT 1 FROM `ent_activity_data` a WHERE a.org_id=o.id AND a.period=CONCAT('2026-',m.mm)
                  AND a.activity_name='电力（外购）' AND a.deleted=0);

-- 安顺：电解铝工艺 1,250 t/月
INSERT INTO `ent_activity_data` (`org_id`,`period_type`,`period`,`activity_type`,`activity_name`,`quantity`,`unit`,
                                 `data_source`,`factor_id`,`factor_value`,`gwp`,`emission_co2e`,`scope`,`data_status`,`create_time`,`deleted`)
SELECT o.id,'MONTH',CONCAT('2026-',m.mm),'PROCESS','电解铝工艺排放',1250.000000,'t','METER',6009,650.000000,NULL,
       ROUND(1250*650,6),'1','CONFIRMED',CONCAT('2026-',m.mm,'-05 09:00:00'),0
FROM `sys_org` o JOIN (SELECT '01' mm UNION ALL SELECT '02' UNION ALL SELECT '03' UNION ALL SELECT '04' UNION ALL
                       SELECT '05' UNION ALL SELECT '06' UNION ALL SELECT '07' UNION ALL SELECT '08' UNION ALL
                       SELECT '09' UNION ALL SELECT '10' UNION ALL SELECT '11' UNION ALL SELECT '12') m
WHERE o.org_code='91520400MA00000012'
  AND NOT EXISTS (SELECT 1 FROM `ent_activity_data` a WHERE a.org_id=o.id AND a.period=CONCAT('2026-',m.mm)
                  AND a.activity_name='电解铝工艺排放' AND a.deleted=0);

-- 安顺：柴油 125 t/月
INSERT INTO `ent_activity_data` (`org_id`,`period_type`,`period`,`activity_type`,`activity_name`,`quantity`,`unit`,
                                 `data_source`,`factor_id`,`factor_value`,`gwp`,`emission_co2e`,`scope`,`data_status`,`create_time`,`deleted`)
SELECT o.id,'MONTH',CONCAT('2026-',m.mm),'ENERGY','柴油',125.000000,'t','METER',6003,3160.000000,NULL,
       ROUND(125*3160,6),'1','CONFIRMED',CONCAT('2026-',m.mm,'-05 09:00:00'),0
FROM `sys_org` o JOIN (SELECT '01' mm UNION ALL SELECT '02' UNION ALL SELECT '03' UNION ALL SELECT '04' UNION ALL
                       SELECT '05' UNION ALL SELECT '06' UNION ALL SELECT '07' UNION ALL SELECT '08' UNION ALL
                       SELECT '09' UNION ALL SELECT '10' UNION ALL SELECT '11' UNION ALL SELECT '12') m
WHERE o.org_code='91520400MA00000012'
  AND NOT EXISTS (SELECT 1 FROM `ent_activity_data` a WHERE a.org_id=o.id AND a.period=CONCAT('2026-',m.mm)
                  AND a.activity_name='柴油' AND a.deleted=0);

-- 黔西南 · 金州电力（火电）：原煤 3,333 t/月
INSERT INTO `ent_activity_data` (`org_id`,`period_type`,`period`,`activity_type`,`activity_name`,`quantity`,`unit`,
                                 `data_source`,`factor_id`,`factor_value`,`gwp`,`emission_co2e`,`scope`,`data_status`,`create_time`,`deleted`)
SELECT o.id,'MONTH',CONCAT('2026-',m.mm),'ENERGY','原煤',3333.000000,'t','METER',6002,1930.000000,NULL,
       ROUND(3333*1930,6),'1','CONFIRMED',CONCAT('2026-',m.mm,'-05 09:00:00'),0
FROM `sys_org` o JOIN (SELECT '01' mm UNION ALL SELECT '02' UNION ALL SELECT '03' UNION ALL SELECT '04' UNION ALL
                       SELECT '05' UNION ALL SELECT '06' UNION ALL SELECT '07' UNION ALL SELECT '08' UNION ALL
                       SELECT '09' UNION ALL SELECT '10' UNION ALL SELECT '11' UNION ALL SELECT '12') m
WHERE o.org_code='91522300MA00000016'
  AND NOT EXISTS (SELECT 1 FROM `ent_activity_data` a WHERE a.org_id=o.id AND a.period=CONCAT('2026-',m.mm)
                  AND a.activity_name='原煤' AND a.deleted=0);

-- 黔西南：外购电力 125 万kWh/月
INSERT INTO `ent_activity_data` (`org_id`,`period_type`,`period`,`activity_type`,`activity_name`,`quantity`,`unit`,
                                 `data_source`,`factor_id`,`factor_value`,`gwp`,`emission_co2e`,`scope`,`data_status`,`create_time`,`deleted`)
SELECT o.id,'MONTH',CONCAT('2026-',m.mm),'ENERGY','电力（外购）',125.000000,'万kWh','METER',6019,5703.000000,NULL,
       ROUND(125*5703,6),'2','CONFIRMED',CONCAT('2026-',m.mm,'-05 09:00:00'),0
FROM `sys_org` o JOIN (SELECT '01' mm UNION ALL SELECT '02' UNION ALL SELECT '03' UNION ALL SELECT '04' UNION ALL
                       SELECT '05' UNION ALL SELECT '06' UNION ALL SELECT '07' UNION ALL SELECT '08' UNION ALL
                       SELECT '09' UNION ALL SELECT '10' UNION ALL SELECT '11' UNION ALL SELECT '12') m
WHERE o.org_code='91522300MA00000016'
  AND NOT EXISTS (SELECT 1 FROM `ent_activity_data` a WHERE a.org_id=o.id AND a.period=CONCAT('2026-',m.mm)
                  AND a.activity_name='电力（外购）' AND a.deleted=0);

-- 黔西南：柴油 242 t/月
INSERT INTO `ent_activity_data` (`org_id`,`period_type`,`period`,`activity_type`,`activity_name`,`quantity`,`unit`,
                                 `data_source`,`factor_id`,`factor_value`,`gwp`,`emission_co2e`,`scope`,`data_status`,`create_time`,`deleted`)
SELECT o.id,'MONTH',CONCAT('2026-',m.mm),'ENERGY','柴油',242.000000,'t','METER',6003,3160.000000,NULL,
       ROUND(242*3160,6),'1','CONFIRMED',CONCAT('2026-',m.mm,'-05 09:00:00'),0
FROM `sys_org` o JOIN (SELECT '01' mm UNION ALL SELECT '02' UNION ALL SELECT '03' UNION ALL SELECT '04' UNION ALL
                       SELECT '05' UNION ALL SELECT '06' UNION ALL SELECT '07' UNION ALL SELECT '08' UNION ALL
                       SELECT '09' UNION ALL SELECT '10' UNION ALL SELECT '11' UNION ALL SELECT '12') m
WHERE o.org_code='91522300MA00000016'
  AND NOT EXISTS (SELECT 1 FROM `ent_activity_data` a WHERE a.org_id=o.id AND a.period=CONCAT('2026-',m.mm)
                  AND a.activity_name='柴油' AND a.deleted=0);

-- 黔东南 · 凯里建材（水泥）：水泥熟料烧成 5,833 t/月
INSERT INTO `ent_activity_data` (`org_id`,`period_type`,`period`,`activity_type`,`activity_name`,`quantity`,`unit`,
                                 `data_source`,`factor_id`,`factor_value`,`gwp`,`emission_co2e`,`scope`,`data_status`,`create_time`,`deleted`)
SELECT o.id,'MONTH',CONCAT('2026-',m.mm),'PROCESS','水泥熟料烧成',5833.000000,'t','METER',6011,530.000000,NULL,
       ROUND(5833*530,6),'1','CONFIRMED',CONCAT('2026-',m.mm,'-05 09:00:00'),0
FROM `sys_org` o JOIN (SELECT '01' mm UNION ALL SELECT '02' UNION ALL SELECT '03' UNION ALL SELECT '04' UNION ALL
                       SELECT '05' UNION ALL SELECT '06' UNION ALL SELECT '07' UNION ALL SELECT '08' UNION ALL
                       SELECT '09' UNION ALL SELECT '10' UNION ALL SELECT '11' UNION ALL SELECT '12') m
WHERE o.org_code='91522600MA00000017'
  AND NOT EXISTS (SELECT 1 FROM `ent_activity_data` a WHERE a.org_id=o.id AND a.period=CONCAT('2026-',m.mm)
                  AND a.activity_name='水泥熟料烧成' AND a.deleted=0);

-- 黔东南：原煤 500 t/月
INSERT INTO `ent_activity_data` (`org_id`,`period_type`,`period`,`activity_type`,`activity_name`,`quantity`,`unit`,
                                 `data_source`,`factor_id`,`factor_value`,`gwp`,`emission_co2e`,`scope`,`data_status`,`create_time`,`deleted`)
SELECT o.id,'MONTH',CONCAT('2026-',m.mm),'ENERGY','原煤',500.000000,'t','METER',6002,1930.000000,NULL,
       ROUND(500*1930,6),'1','CONFIRMED',CONCAT('2026-',m.mm,'-05 09:00:00'),0
FROM `sys_org` o JOIN (SELECT '01' mm UNION ALL SELECT '02' UNION ALL SELECT '03' UNION ALL SELECT '04' UNION ALL
                       SELECT '05' UNION ALL SELECT '06' UNION ALL SELECT '07' UNION ALL SELECT '08' UNION ALL
                       SELECT '09' UNION ALL SELECT '10' UNION ALL SELECT '11' UNION ALL SELECT '12') m
WHERE o.org_code='91522600MA00000017'
  AND NOT EXISTS (SELECT 1 FROM `ent_activity_data` a WHERE a.org_id=o.id AND a.period=CONCAT('2026-',m.mm)
                  AND a.activity_name='原煤' AND a.deleted=0);

-- 黔东南：外购电力 100 万kWh/月
INSERT INTO `ent_activity_data` (`org_id`,`period_type`,`period`,`activity_type`,`activity_name`,`quantity`,`unit`,
                                 `data_source`,`factor_id`,`factor_value`,`gwp`,`emission_co2e`,`scope`,`data_status`,`create_time`,`deleted`)
SELECT o.id,'MONTH',CONCAT('2026-',m.mm),'ENERGY','电力（外购）',100.000000,'万kWh','METER',6019,5703.000000,NULL,
       ROUND(100*5703,6),'2','CONFIRMED',CONCAT('2026-',m.mm,'-05 09:00:00'),0
FROM `sys_org` o JOIN (SELECT '01' mm UNION ALL SELECT '02' UNION ALL SELECT '03' UNION ALL SELECT '04' UNION ALL
                       SELECT '05' UNION ALL SELECT '06' UNION ALL SELECT '07' UNION ALL SELECT '08' UNION ALL
                       SELECT '09' UNION ALL SELECT '10' UNION ALL SELECT '11' UNION ALL SELECT '12') m
WHERE o.org_code='91522600MA00000017'
  AND NOT EXISTS (SELECT 1 FROM `ent_activity_data` a WHERE a.org_id=o.id AND a.period=CONCAT('2026-',m.mm)
                  AND a.activity_name='电力（外购）' AND a.deleted=0);

-- 黔东南：柴油 8 t/月
INSERT INTO `ent_activity_data` (`org_id`,`period_type`,`period`,`activity_type`,`activity_name`,`quantity`,`unit`,
                                 `data_source`,`factor_id`,`factor_value`,`gwp`,`emission_co2e`,`scope`,`data_status`,`create_time`,`deleted`)
SELECT o.id,'MONTH',CONCAT('2026-',m.mm),'ENERGY','柴油',8.000000,'t','METER',6003,3160.000000,NULL,
       ROUND(8*3160,6),'1','CONFIRMED',CONCAT('2026-',m.mm,'-05 09:00:00'),0
FROM `sys_org` o JOIN (SELECT '01' mm UNION ALL SELECT '02' UNION ALL SELECT '03' UNION ALL SELECT '04' UNION ALL
                       SELECT '05' UNION ALL SELECT '06' UNION ALL SELECT '07' UNION ALL SELECT '08' UNION ALL
                       SELECT '09' UNION ALL SELECT '10' UNION ALL SELECT '11' UNION ALL SELECT '12') m
WHERE o.org_code='91522600MA00000017'
  AND NOT EXISTS (SELECT 1 FROM `ent_activity_data` a WHERE a.org_id=o.id AND a.period=CONCAT('2026-',m.mm)
                  AND a.activity_name='柴油' AND a.deleted=0);

-- 黔南 · 某磷化工（1015）：原煤 1,667 t/月
INSERT INTO `ent_activity_data` (`org_id`,`period_type`,`period`,`activity_type`,`activity_name`,`quantity`,`unit`,
                                 `data_source`,`factor_id`,`factor_value`,`gwp`,`emission_co2e`,`scope`,`data_status`,`create_time`,`deleted`)
SELECT o.id,'MONTH',CONCAT('2026-',m.mm),'ENERGY','原煤',1667.000000,'t','METER',6002,1930.000000,NULL,
       ROUND(1667*1930,6),'1','CONFIRMED',CONCAT('2026-',m.mm,'-05 09:00:00'),0
FROM `sys_org` o JOIN (SELECT '01' mm UNION ALL SELECT '02' UNION ALL SELECT '03' UNION ALL SELECT '04' UNION ALL
                       SELECT '05' UNION ALL SELECT '06' UNION ALL SELECT '07' UNION ALL SELECT '08' UNION ALL
                       SELECT '09' UNION ALL SELECT '10' UNION ALL SELECT '11' UNION ALL SELECT '12') m
WHERE o.org_code='91522700MA00000015'
  AND NOT EXISTS (SELECT 1 FROM `ent_activity_data` a WHERE a.org_id=o.id AND a.period=CONCAT('2026-',m.mm)
                  AND a.activity_name='原煤' AND a.deleted=0);

-- 黔南：磷酸 3,333 t/月（范围三 · 原辅料隐含碳）
INSERT INTO `ent_activity_data` (`org_id`,`period_type`,`period`,`activity_type`,`activity_name`,`quantity`,`unit`,
                                 `data_source`,`factor_id`,`factor_value`,`gwp`,`emission_co2e`,`scope`,`data_status`,`create_time`,`deleted`)
SELECT o.id,'MONTH',CONCAT('2026-',m.mm),'MATERIAL','磷酸',3333.000000,'t','MANUAL',6008,420.000000,NULL,
       ROUND(3333*420,6),'3','CONFIRMED',CONCAT('2026-',m.mm,'-05 09:00:00'),0
FROM `sys_org` o JOIN (SELECT '01' mm UNION ALL SELECT '02' UNION ALL SELECT '03' UNION ALL SELECT '04' UNION ALL
                       SELECT '05' UNION ALL SELECT '06' UNION ALL SELECT '07' UNION ALL SELECT '08' UNION ALL
                       SELECT '09' UNION ALL SELECT '10' UNION ALL SELECT '11' UNION ALL SELECT '12') m
WHERE o.org_code='91522700MA00000015'
  AND NOT EXISTS (SELECT 1 FROM `ent_activity_data` a WHERE a.org_id=o.id AND a.period=CONCAT('2026-',m.mm)
                  AND a.activity_name='磷酸' AND a.deleted=0);

-- 黔南：外购电力 208 万kWh/月
INSERT INTO `ent_activity_data` (`org_id`,`period_type`,`period`,`activity_type`,`activity_name`,`quantity`,`unit`,
                                 `data_source`,`factor_id`,`factor_value`,`gwp`,`emission_co2e`,`scope`,`data_status`,`create_time`,`deleted`)
SELECT o.id,'MONTH',CONCAT('2026-',m.mm),'ENERGY','电力（外购）',208.000000,'万kWh','METER',6019,5703.000000,NULL,
       ROUND(208*5703,6),'2','CONFIRMED',CONCAT('2026-',m.mm,'-05 09:00:00'),0
FROM `sys_org` o JOIN (SELECT '01' mm UNION ALL SELECT '02' UNION ALL SELECT '03' UNION ALL SELECT '04' UNION ALL
                       SELECT '05' UNION ALL SELECT '06' UNION ALL SELECT '07' UNION ALL SELECT '08' UNION ALL
                       SELECT '09' UNION ALL SELECT '10' UNION ALL SELECT '11' UNION ALL SELECT '12') m
WHERE o.org_code='91522700MA00000015'
  AND NOT EXISTS (SELECT 1 FROM `ent_activity_data` a WHERE a.org_id=o.id AND a.period=CONCAT('2026-',m.mm)
                  AND a.activity_name='电力（外购）' AND a.deleted=0);

-- 黔南：柴油 58 t/月
INSERT INTO `ent_activity_data` (`org_id`,`period_type`,`period`,`activity_type`,`activity_name`,`quantity`,`unit`,
                                 `data_source`,`factor_id`,`factor_value`,`gwp`,`emission_co2e`,`scope`,`data_status`,`create_time`,`deleted`)
SELECT o.id,'MONTH',CONCAT('2026-',m.mm),'ENERGY','柴油',58.000000,'t','METER',6003,3160.000000,NULL,
       ROUND(58*3160,6),'1','CONFIRMED',CONCAT('2026-',m.mm,'-05 09:00:00'),0
FROM `sys_org` o JOIN (SELECT '01' mm UNION ALL SELECT '02' UNION ALL SELECT '03' UNION ALL SELECT '04' UNION ALL
                       SELECT '05' UNION ALL SELECT '06' UNION ALL SELECT '07' UNION ALL SELECT '08' UNION ALL
                       SELECT '09' UNION ALL SELECT '10' UNION ALL SELECT '11' UNION ALL SELECT '12') m
WHERE o.org_code='91522700MA00000015'
  AND NOT EXISTS (SELECT 1 FROM `ent_activity_data` a WHERE a.org_id=o.id AND a.period=CONCAT('2026-',m.mm)
                  AND a.activity_name='柴油' AND a.deleted=0);

-- ----------------------------------------------------------------------------
-- 3) 2025 年度数据（同比口径）：按 2026 年 92% 平移，便于大屏同比展示
-- ----------------------------------------------------------------------------
INSERT INTO `ent_activity_data` (`org_id`,`period_type`,`period`,`activity_type`,`activity_name`,`quantity`,`unit`,
                                 `data_source`,`source_ref`,`factor_id`,`factor_value`,`gwp`,`emission_co2e`,`scope`,
                                 `data_status`,`create_time`,`deleted`)
SELECT a.org_id,a.period_type,REPLACE(a.period,'2026','2025'),a.activity_type,a.activity_name,
       ROUND(a.quantity*0.92,6),a.unit,a.data_source,a.source_ref,a.factor_id,a.factor_value,a.gwp,
       ROUND(a.emission_co2e*0.92,6),a.scope,a.data_status,TIMESTAMPADD(YEAR,-1,a.create_time),0
FROM `ent_activity_data` a
JOIN `sys_org` o ON o.id=a.org_id
WHERE a.deleted=0 AND a.period LIKE '2026-%'
  AND o.org_code IN ('91520400MA00000012','91522700MA00000015','91522300MA00000016','91522600MA00000017')
  AND NOT EXISTS (SELECT 1 FROM `ent_activity_data` b
                  WHERE b.org_id=a.org_id AND b.period=REPLACE(a.period,'2026','2025')
                    AND b.activity_name=a.activity_name AND b.deleted=0);
