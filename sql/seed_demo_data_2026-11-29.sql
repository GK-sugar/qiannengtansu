-- ============================================================================
-- 黔能碳溯 · 演示数据重建（2026-11-29）
-- 1) 清理测试脏数据 / 重复数据
-- 2) 全库移除日本合作方，替换为德国/荷兰/比利时合作方
-- 3) 按阶段补齐真实数据库演示数据（活动数据 / 瓦斯 / CBAM / 碳账户 / 足迹 / 核查）
-- 说明：本脚本会重置 org 1001、1002 的活动数据与相关业务演示行，属幂等可重跑。
-- ============================================================================

-- ---------- 1. 清理 ----------
DELETE FROM ent_activity_data WHERE org_id IN (1001,1002);
DELETE FROM ent_vam_record WHERE org_id=1001;
DELETE FROM ent_cbam_declaration WHERE org_id=1001;
DELETE FROM ent_cbam_installation WHERE org_id=1001;
DELETE FROM ent_carbon_account WHERE org_id IN (1001,1002);
DELETE FROM ent_product_footprint WHERE org_id=1001;
DELETE FROM gov_verification_finding;
-- 重复 / 无意义物流记录
DELETE FROM ent_logistics_trip WHERE id IN (6132);
-- 同一企业、同一线路、同一运输方式的重复行程仅保留最早一条
DELETE t1 FROM ent_logistics_trip t1
JOIN ent_logistics_trip t2
  ON t1.org_id = t2.org_id AND t1.start_name = t2.start_name AND t1.end_name = t2.end_name
 AND t1.transport_mode = t2.transport_mode AND t1.id > t2.id
WHERE t1.deleted = 0 AND t2.deleted = 0;

-- ---------- 2. 全库文字替换：日本 → 德国体系 ----------
DROP PROCEDURE IF EXISTS qnct_replace_text;
DELIMITER $$
CREATE PROCEDURE qnct_replace_text(IN old_s VARCHAR(64), IN new_s VARCHAR(64))
BEGIN
  DECLARE done INT DEFAULT 0;
  DECLARE v_table VARCHAR(64);
  DECLARE v_col VARCHAR(64);
  DECLARE cur CURSOR FOR
    SELECT table_name, column_name FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND data_type IN ('varchar','char','text','mediumtext','longtext')
      AND table_name NOT IN ('sys_audit_log');
  DECLARE CONTINUE HANDLER FOR NOT FOUND SET done = 1;
  OPEN cur;
  read_loop: LOOP
    FETCH cur INTO v_table, v_col;
    IF done = 1 THEN
      LEAVE read_loop;
    END IF;
    SET @sql = CONCAT('UPDATE `', v_table, '` SET `', v_col, '` = REPLACE(`', v_col, '`, ''', old_s, ''', ''', new_s, ''') WHERE `', v_col, '` LIKE ''%', old_s, '%''');
    PREPARE stmt FROM @sql;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
  END LOOP;
  CLOSE cur;
END$$
DELIMITER ;

CALL qnct_replace_text('日本製鉄株式会社', '蒂森克虏伯钢铁欧洲公司');
CALL qnct_replace_text('Panasonic Energy Co., Ltd.', 'Northvolt AB');
CALL qnct_replace_text('住友金属矿山株式会社', '优美科新能源材料');
CALL qnct_replace_text('山田健一', 'Hans Müller');
CALL qnct_replace_text('佐藤光', 'Lars Nilsson');
CALL qnct_replace_text('高桥俊', 'Pierre Dubois');
CALL qnct_replace_text('日本东京港', '德国汉堡港');
CALL qnct_replace_text('日本东京', '德国汉堡');
CALL qnct_replace_text('日本大阪', '荷兰鹿特丹');
CALL qnct_replace_text('日本横滨', '比利时安特卫普');
CALL qnct_replace_text('日本名古屋', '德国慕尼黑');
CALL qnct_replace_text('日本神户', '德国杜伊斯堡');
CALL qnct_replace_text('日本', '德国');
CALL qnct_replace_text('JP-', 'DE-');
CALL qnct_replace_text('+81-', '+49-');
DROP PROCEDURE IF EXISTS qnct_replace_text;

-- ---------- 3.1 活动数据：org 1001 全 12 个月 ----------
INSERT INTO ent_activity_data
  (org_id,period_type,period,activity_type,activity_name,quantity,unit,data_source,factor_id,factor_value,emission_co2e,scope,data_status,create_time)
SELECT 1001,'MONTH',CONCAT('2026-',LPAD(m.n,2,'0')),'ENERGY','原煤',
       ROUND(1250*m.k,3),'t','METER',6002,1930.000000,ROUND(1250*m.k*1930,6),'1',
       CASE WHEN m.n>=12 THEN 'DRAFT' ELSE 'CONFIRMED' END,
       CONCAT('2026-',LPAD(m.n,2,'0'),'-05 09:00:00')
FROM (SELECT 1 n,1.08 k UNION ALL SELECT 2,0.92 UNION ALL SELECT 3,1.00 UNION ALL SELECT 4,1.05 UNION ALL SELECT 5,0.97 UNION ALL SELECT 6,1.02
      UNION ALL SELECT 7,1.10 UNION ALL SELECT 8,1.06 UNION ALL SELECT 9,1.03 UNION ALL SELECT 10,1.04 UNION ALL SELECT 11,1.01 UNION ALL SELECT 12,0.99) m;

INSERT INTO ent_activity_data
  (org_id,period_type,period,activity_type,activity_name,quantity,unit,data_source,factor_id,factor_value,emission_co2e,scope,data_status,create_time)
SELECT 1001,'MONTH',CONCAT('2026-',LPAD(m.n,2,'0')),'ENERGY','电力（外购）',
       ROUND(830*m.k,3),'万kWh','METER',6019,5703.000000,ROUND(830*m.k*5703,6),'2',
       CASE WHEN m.n>=12 THEN 'DRAFT' ELSE 'CONFIRMED' END,
       CONCAT('2026-',LPAD(m.n,2,'0'),'-05 09:10:00')
FROM (SELECT 1 n,1.07 k UNION ALL SELECT 2,0.93 UNION ALL SELECT 3,1.01 UNION ALL SELECT 4,1.04 UNION ALL SELECT 5,0.98 UNION ALL SELECT 6,1.00
      UNION ALL SELECT 7,1.09 UNION ALL SELECT 8,1.05 UNION ALL SELECT 9,0.96 UNION ALL SELECT 10,1.02 UNION ALL SELECT 11,1.00 UNION ALL SELECT 12,0.98) m;

INSERT INTO ent_activity_data
  (org_id,period_type,period,activity_type,activity_name,quantity,unit,data_source,factor_id,factor_value,emission_co2e,scope,data_status,create_time)
SELECT 1001,'MONTH',CONCAT('2026-',LPAD(m.n,2,'0')),'ENERGY','柴油',
       ROUND(35*m.k,3),'t','METER',6003,3160.000000,ROUND(35*m.k*3160,6),'1',
       CASE WHEN m.n>=12 THEN 'DRAFT' ELSE 'CONFIRMED' END,
       CONCAT('2026-',LPAD(m.n,2,'0'),'-05 09:20:00')
FROM (SELECT 1 n,1.10 k UNION ALL SELECT 2,0.90 UNION ALL SELECT 3,0.98 UNION ALL SELECT 4,1.06 UNION ALL SELECT 5,0.95 UNION ALL SELECT 6,1.03
      UNION ALL SELECT 7,1.12 UNION ALL SELECT 8,1.07 UNION ALL SELECT 9,0.94 UNION ALL SELECT 10,1.05 UNION ALL SELECT 11,1.01 UNION ALL SELECT 12,0.97) m;

INSERT INTO ent_activity_data
  (org_id,period_type,period,activity_type,activity_name,quantity,unit,data_source,factor_id,factor_value,emission_co2e,scope,data_status,create_time)
SELECT 1001,'MONTH',CONCAT('2026-',LPAD(m.n,2,'0')),'TRANSPORT','公路运输',
       ROUND(56000*m.k,3),'t·km','SUPPLY',6013,0.078000,ROUND(56000*m.k*0.078,6),'3',
       CASE WHEN m.n>=12 THEN 'DRAFT' ELSE 'CONFIRMED' END,
       CONCAT('2026-',LPAD(m.n,2,'0'),'-05 09:30:00')
FROM (SELECT 1 n,1.06 k UNION ALL SELECT 2,0.94 UNION ALL SELECT 3,1.02 UNION ALL SELECT 4,1.03 UNION ALL SELECT 5,0.99 UNION ALL SELECT 6,1.01
      UNION ALL SELECT 7,1.08 UNION ALL SELECT 8,1.04 UNION ALL SELECT 9,0.97 UNION ALL SELECT 10,1.02 UNION ALL SELECT 11,1.00 UNION ALL SELECT 12,0.98) m;

-- 2025 下半年（历史对比）
INSERT INTO ent_activity_data
  (org_id,period_type,period,activity_type,activity_name,quantity,unit,data_source,factor_id,factor_value,emission_co2e,scope,data_status,create_time)
SELECT 1001,'MONTH',CONCAT('2025-',LPAD(m.n,2,'0')),'ENERGY','原煤',
       ROUND(1380*m.k,3),'t','METER',6002,1930.000000,ROUND(1380*m.k*1930,6),'1','CONFIRMED',
       CONCAT('2025-',LPAD(m.n,2,'0'),'-05 09:00:00')
FROM (SELECT 7 n,1.00 k UNION ALL SELECT 8,1.04 UNION ALL SELECT 9,0.98 UNION ALL SELECT 10,1.05 UNION ALL SELECT 11,1.02 UNION ALL SELECT 12,1.06) m;

INSERT INTO ent_activity_data
  (org_id,period_type,period,activity_type,activity_name,quantity,unit,data_source,factor_id,factor_value,emission_co2e,scope,data_status,create_time)
SELECT 1001,'MONTH',CONCAT('2025-',LPAD(m.n,2,'0')),'ENERGY','电力（外购）',
       ROUND(900*m.k,3),'万kWh','METER',6019,5703.000000,ROUND(900*m.k*5703,6),'2','CONFIRMED',
       CONCAT('2025-',LPAD(m.n,2,'0'),'-05 09:10:00')
FROM (SELECT 7 n,1.00 k UNION ALL SELECT 8,1.03 UNION ALL SELECT 9,0.97 UNION ALL SELECT 10,1.04 UNION ALL SELECT 11,1.01 UNION ALL SELECT 12,1.05) m;

INSERT INTO ent_activity_data
  (org_id,period_type,period,activity_type,activity_name,quantity,unit,data_source,factor_id,factor_value,emission_co2e,scope,data_status,create_time)
SELECT 1001,'MONTH',CONCAT('2025-',LPAD(m.n,2,'0')),'TRANSPORT','公路运输',
       ROUND(61000*m.k,3),'t·km','SUPPLY',6013,0.078000,ROUND(61000*m.k*0.078,6),'3','CONFIRMED',
       CONCAT('2025-',LPAD(m.n,2,'0'),'-05 09:30:00')
FROM (SELECT 7 n,1.00 k UNION ALL SELECT 8,1.02 UNION ALL SELECT 9,0.99 UNION ALL SELECT 10,1.03 UNION ALL SELECT 11,1.01 UNION ALL SELECT 12,1.04) m;

-- ---------- 3.2 活动数据：org 1002 全 12 个月 ----------
INSERT INTO ent_activity_data
  (org_id,period_type,period,activity_type,activity_name,quantity,unit,data_source,factor_id,factor_value,emission_co2e,scope,data_status,create_time)
SELECT 1002,'MONTH',CONCAT('2026-',LPAD(m.n,2,'0')),'ENERGY','电力（外购）',
       ROUND(420*m.k,3),'万kWh','METER',6019,5703.000000,ROUND(420*m.k*5703,6),'2',
       CASE WHEN m.n>=12 THEN 'DRAFT' ELSE 'CONFIRMED' END,
       CONCAT('2026-',LPAD(m.n,2,'0'),'-06 10:00:00')
FROM (SELECT 1 n,1.05 k UNION ALL SELECT 2,0.95 UNION ALL SELECT 3,1.00 UNION ALL SELECT 4,1.02 UNION ALL SELECT 5,0.98 UNION ALL SELECT 6,1.01
      UNION ALL SELECT 7,1.06 UNION ALL SELECT 8,1.03 UNION ALL SELECT 9,0.97 UNION ALL SELECT 10,1.01 UNION ALL SELECT 11,0.99 UNION ALL SELECT 12,1.00) m;

INSERT INTO ent_activity_data
  (org_id,period_type,period,activity_type,activity_name,quantity,unit,data_source,factor_id,factor_value,emission_co2e,scope,data_status,create_time)
SELECT 1002,'MONTH',CONCAT('2026-',LPAD(m.n,2,'0')),'ENERGY','天然气',
       ROUND(38*m.k,3),'千m3','METER',6004,2162.000000,ROUND(38*m.k*2162,6),'1',
       CASE WHEN m.n>=12 THEN 'DRAFT' ELSE 'CONFIRMED' END,
       CONCAT('2026-',LPAD(m.n,2,'0'),'-06 10:10:00')
FROM (SELECT 1 n,1.03 k UNION ALL SELECT 2,0.96 UNION ALL SELECT 3,1.01 UNION ALL SELECT 4,1.04 UNION ALL SELECT 5,0.97 UNION ALL SELECT 6,1.00
      UNION ALL SELECT 7,1.05 UNION ALL SELECT 8,1.02 UNION ALL SELECT 9,0.98 UNION ALL SELECT 10,1.02 UNION ALL SELECT 11,1.00 UNION ALL SELECT 12,0.99) m;

INSERT INTO ent_activity_data
  (org_id,period_type,period,activity_type,activity_name,quantity,unit,data_source,factor_id,factor_value,emission_co2e,scope,data_status,create_time)
SELECT 1002,'MONTH',CONCAT('2026-',LPAD(m.n,2,'0')),'TRANSPORT','公路运输',
       ROUND(32000*m.k,3),'t·km','SUPPLY',6013,0.078000,ROUND(32000*m.k*0.078,6),'3',
       CASE WHEN m.n>=12 THEN 'DRAFT' ELSE 'CONFIRMED' END,
       CONCAT('2026-',LPAD(m.n,2,'0'),'-06 10:20:00')
FROM (SELECT 1 n,1.02 k UNION ALL SELECT 2,0.97 UNION ALL SELECT 3,1.00 UNION ALL SELECT 4,1.03 UNION ALL SELECT 5,0.98 UNION ALL SELECT 6,1.01
      UNION ALL SELECT 7,1.04 UNION ALL SELECT 8,1.02 UNION ALL SELECT 9,0.99 UNION ALL SELECT 10,1.01 UNION ALL SELECT 11,1.00 UNION ALL SELECT 12,1.00) m;

-- ---------- 3.3 瓦斯台账：org 1001 12 个月 ----------
INSERT INTO ent_vam_record
  (org_id,period,mine_name,drainage_volume,ch4_conc,pure_flow,utilization_volume,destroyed_volume,vam_volume,emission_co2e,compliance_status,violation_note)
SELECT 1001, CONCAT('2026-',LPAD(t.n,2,'0')), '主矿井', t.dr, t.cc, t.pf, t.ut, t.de, t.vam,
       ROUND((((t.dr-t.ut-t.de)*10000*t.cc/100) + (t.vam*10000*0.0075)) * 0.717/1000 * 28, 4),
       CASE WHEN t.cc>8 AND t.pf>10 THEN 'WARNING' ELSE 'COMPLIANT' END,
       CASE WHEN t.cc>8 AND t.pf>10 THEN '已触发 GB 21522 阈值，现有矿井过渡期至 2027-04-01，请提前建设利用/销毁设施' ELSE '未触发禁止排放条件' END
FROM (
  SELECT 1 n,118.0 dr,10.2 cc,9.4 pf,38.0 ut,9.0 de,240.0 vam UNION ALL
  SELECT 2,122.5,11.0,10.8,40.0,10.0,248.0 UNION ALL
  SELECT 3,120.0,9.6,8.8,42.0,11.0,235.0 UNION ALL
  SELECT 4,126.8,12.4,12.6,44.0,12.0,262.0 UNION ALL
  SELECT 5,119.4,8.9,8.1,40.0,10.0,230.0 UNION ALL
  SELECT 6,124.2,10.5,9.9,41.0,10.0,245.0 UNION ALL
  SELECT 7,131.0,13.1,13.4,46.0,13.0,275.0 UNION ALL
  SELECT 8,128.6,11.8,11.2,45.0,12.0,268.0 UNION ALL
  SELECT 9,121.8,9.2,8.5,42.0,10.0,238.0 UNION ALL
  SELECT 10,127.4,10.9,10.4,43.0,11.0,252.0 UNION ALL
  SELECT 11,123.6,8.7,8.0,41.0,10.0,232.0 UNION ALL
  SELECT 12,125.2,10.1,9.6,42.0,10.0,246.0
) t;

-- ---------- 3.4 CBAM 安装设施 + 年度申报 ----------
INSERT INTO ent_cbam_installation
  (org_id,installation_code,name,cn_code,country_region,latitude,longitude,capacity,process_route,parent_company,verifier,status)
VALUES
  (1001,'INST-GZ-STEEL-01','贵阳钢厂一厂（高炉-转炉）','7207','中国·贵州',26.647000,106.630000,1200000,'高炉-转炉','黔能钢铁集团','中环低碳核查中心','VERIFIED'),
  (1001,'INST-GZ-STEEL-02','贵阳钢厂二厂（电炉短流程）','7207','中国·贵州',26.652000,106.641000,600000,'电弧炉短流程','黔能钢铁集团','中环低碳核查中心','REGISTERED'),
  (1001,'INST-ZY-AL-01','遵义铝业电解车间','7601','中国·贵州',27.725000,106.927000,450000,'预焙阳极电解','黔能铝业集团','TÜV 南德','VERIFIED');

INSERT INTO ent_cbam_declaration
  (org_id,installation_id,period_year,cn_code,product_name,export_qty,direct_emission,indirect_emission,embedded_emission,free_allowance_pct,eua_price,certificate_cost,exempt,status)
SELECT 1001, i.id, y.yr, '7207', '粗钢（钢坯）', y.qty, y.de, y.ie, y.de,
       CASE y.yr WHEN 2026 THEN 97.50 WHEN 2027 THEN 95.00 WHEN 2028 THEN 90.00 WHEN 2029 THEN 77.50
                 WHEN 2030 THEN 51.50 WHEN 2031 THEN 39.00 WHEN 2032 THEN 26.50 WHEN 2033 THEN 14.00 ELSE 0 END,
       87.2700,
       ROUND(y.de*(1-(CASE y.yr WHEN 2026 THEN 97.50 WHEN 2027 THEN 95.00 WHEN 2028 THEN 90.00 WHEN 2029 THEN 77.50
                 WHEN 2030 THEN 51.50 WHEN 2031 THEN 39.00 WHEN 2032 THEN 26.50 WHEN 2033 THEN 14.00 ELSE 0 END)/100)*87.27,2),
       0,'DRAFT'
FROM ent_cbam_installation i
JOIN (SELECT 2026 yr,120 qty,2100 de,340 ie UNION ALL SELECT 2027,150,2050,330 UNION ALL SELECT 2028,180,1980,320) y
WHERE i.installation_code='INST-GZ-STEEL-01';

INSERT INTO ent_cbam_declaration
  (org_id,installation_id,period_year,cn_code,product_name,export_qty,direct_emission,indirect_emission,embedded_emission,free_allowance_pct,eua_price,certificate_cost,exempt,status)
SELECT 1001, i.id, 2026, '7601', '原铝锭', 30, 520, 90, 520, 97.50, 87.2700, 0.00, 1, 'DRAFT'
FROM ent_cbam_installation i WHERE i.installation_code='INST-ZY-AL-01';

-- ---------- 3.5 企业碳账户（按活动数据实时汇总） ----------
INSERT INTO ent_carbon_account (org_id,period_year,quota,actual_emission,ccer_offset,balance,compliance_status)
SELECT 1001,2026,92000,ROUND(COALESCE(SUM(emission_co2e),0)/1000,4),800,0,'PENDING'
FROM ent_activity_data WHERE org_id=1001 AND period LIKE '2026%' AND deleted=0;

INSERT INTO ent_carbon_account (org_id,period_year,quota,actual_emission,ccer_offset,balance,compliance_status)
SELECT 1001,2025,48000,ROUND(COALESCE(SUM(emission_co2e),0)/1000,4),600,0,'PENDING'
FROM ent_activity_data WHERE org_id=1001 AND period LIKE '2025%' AND deleted=0;

INSERT INTO ent_carbon_account (org_id,period_year,quota,actual_emission,ccer_offset,balance,compliance_status)
SELECT 1002,2026,31000,ROUND(COALESCE(SUM(emission_co2e),0)/1000,4),300,0,'PENDING'
FROM ent_activity_data WHERE org_id=1002 AND period LIKE '2026%' AND deleted=0;

UPDATE ent_carbon_account SET balance=ROUND(quota+ccer_offset-actual_emission,4),
  compliance_status=CASE WHEN quota+ccer_offset-actual_emission>0 THEN 'SURPLUS'
    WHEN quota+ccer_offset-actual_emission<0 THEN 'DEFICIT' ELSE 'BALANCED' END
WHERE org_id IN (1001,1002);

-- ---------- 3.6 产品碳足迹 / EPD ----------
INSERT INTO ent_product_footprint
  (org_id,product_name,functional_unit,period,output_qty,total_co2e,per_unit,standard,boundary,epd_no,epd_status)
VALUES
  (1001,'洗选精煤','1 t','2026-10',20000,13718320.0000,685.916000,'ISO14067','摇篮到大门（Cradle-to-Gate）','EPD-CN-2026-00001','DECLARED'),
  (1001,'动力煤','1 t','2026-09',26000,14205800.0000,546.377000,'ISO14067','摇篮到大门（Cradle-to-Gate）',NULL,'NONE'),
  (1001,'焦炭','1 t','2026-08',12000,23511800.0000,1959.317000,'GB_T_24067','摇篮到大门（Cradle-to-Gate）',NULL,'NONE'),
  (1001,'煤制甲醇','1 t','2026-07',8000,16334400.0000,2041.800000,'ISO14067','摇篮到大门（Cradle-to-Gate）','EPD-CN-2026-00002','DECLARED'),
  (1001,'煅烧煤矸石','1 t','2026-06',15000,6469500.0000,431.300000,'PAS2050','摇篮到大门（Cradle-to-Gate）',NULL,'NONE');

-- ---------- 3.7 核查工作台发现项 ----------
INSERT INTO gov_verification_finding (task_id,task_no,ent_name,category,content,risk,owner,deadline,status)
SELECT id,task_no,CONCAT('企业(',org_id,')'),'SAMPLING','确定本期抽样范围：能源台账、磅单、化验单共 3 类凭证','中','王工','2026-12-15','CLOSED'
FROM gov_inspection_task ORDER BY id DESC LIMIT 1;
INSERT INTO gov_verification_finding (task_id,task_no,ent_name,category,content,risk,owner,deadline,status)
SELECT id,task_no,CONCAT('企业(',org_id,')'),'FINDING','外购电发票与电网结算单存在 6.8% 差异，需说明原因','高','李工','2026-12-20','OPEN'
FROM gov_inspection_task ORDER BY id DESC LIMIT 1;
INSERT INTO gov_verification_finding (task_id,task_no,ent_name,category,content,risk,owner,deadline,status)
SELECT id,task_no,CONCAT('企业(',org_id,')'),'CAP','补充 2026-10 原煤入厂磅单扫描件并建立月度三级复核','中','赵工','2026-12-31','OPEN'
FROM gov_inspection_task ORDER BY id DESC LIMIT 1 OFFSET 1;
INSERT INTO gov_verification_finding (task_id,task_no,ent_name,category,content,risk,owner,deadline,status)
SELECT id,task_no,CONCAT('企业(',org_id,')'),'FINDING','化验单低位发热量与缺省值偏差超过 8%，建议采用实测值重算','中','李工','2026-12-25','OPEN'
FROM gov_inspection_task ORDER BY id DESC LIMIT 1 OFFSET 2;
INSERT INTO gov_verification_finding (task_id,task_no,ent_name,category,content,risk,owner,deadline,status)
SELECT id,task_no,CONCAT('企业(',org_id,')'),'STATEMENT','现场核查未见异常，出具核查声明，建议按现有口径完成年度核算','低','王工','2026-12-10','CLOSED'
FROM gov_inspection_task ORDER BY id DESC LIMIT 1 OFFSET 3;
INSERT INTO gov_verification_finding (task_id,task_no,ent_name,category,content,risk,owner,deadline,status)
SELECT id,task_no,CONCAT('企业(',org_id,')'),'FINDING','运输周转量台账与 GPS 轨迹存在 4.2% 偏差，需补正','中','赵工','2026-12-28','OPEN'
FROM gov_inspection_task ORDER BY id DESC LIMIT 1 OFFSET 4;
INSERT INTO gov_verification_finding (task_id,task_no,ent_name,category,content,risk,owner,deadline,status)
SELECT id,task_no,CONCAT('企业(',org_id,')'),'CAP','完善能源计量器具台账并附校准记录','低','李工','2027-01-15','OPEN'
FROM gov_inspection_task ORDER BY id DESC LIMIT 1 OFFSET 5;
INSERT INTO gov_verification_finding (task_id,task_no,ent_name,category,content,risk,owner,deadline,status)
SELECT id,task_no,CONCAT('企业(',org_id,')'),'SAMPLING','抽查 2 个批次煤样送第三方实验室复核，结果待回传','中','王工','2026-12-18','CLOSED'
FROM gov_inspection_task ORDER BY id DESC LIMIT 1 OFFSET 6;

SELECT 'seed demo data applied' AS result;
