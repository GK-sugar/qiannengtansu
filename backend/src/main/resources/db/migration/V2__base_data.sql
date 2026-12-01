-- ============================================================================
-- Flyway Migration: V2__base_data
-- Flyway placeholders: user=${flyway:user}, db=${flyway:database}
-- ============================================================================

-- ============================================================================
-- 黔能碳溯 · 生产共用基础数据
-- 在空库执行 schema.sql 后执行；仅含角色、字典、平台配置和平台排放因子。
-- 不包含演示组织、用户或业务记录。
-- ============================================================================

INSERT INTO `sys_role` (`id`,`role_code`,`role_name`,`role_type`,`data_scope`,`remark`) VALUES
  (1,'SUPER_ADMIN','超级管理员','ADMIN','ALL','平台最高权限，RBAC/监控/审计/哈希链'),
  (2,'GOV_ADMIN','省厅管理员','GOV','ALL','省厅监管端管理'),
  (3,'GOV_REVIEWER','省厅审核员','GOV','REGION','智能初审台操作'),
  (4,'GOV_INSPECTOR','省厅执法员','GOV','SELF','核查任务执行与H5打卡'),
  (5,'AGENCY_REVIEWER','第三方核查员','AGENCY','SELF','国际合规复核'),
  (6,'ENT_ADMIN','企业管理员','ENTERPRISE','ORG','企业管理端'),
  (7,'ENT_USER','企业用户','ENTERPRISE','SELF','企业填报/查看'),
  (8,'NATIONAL_REVIEWER','国家级终审员','NATIONAL','ALL','国家终审发证与跨国互认');

INSERT INTO `sys_config` (`config_key`,`config_value`,`config_desc`,`is_secret`) VALUES
  ('system.name','黔能碳溯','系统名称',0),
  ('system.version','0.1.0','当前版本',0),
  ('rule.anomaly.default_threshold','0.2','初审异常默认波动阈值(±20%)',0),
  ('hashchain.genesis','0000000000000000000000000000000000000000000000000000000000000000','哈希链创世块哈希',0);

INSERT INTO `sys_dict_type` (`dict_code`,`dict_name`,`remark`) VALUES
  ('TRANSPORT_MODE','运输方式','公路/铁路/水运'),
  ('CREDIT_LEVEL','绿色金融信用等级','AAA/AA/A/B'),
  ('PACKAGE_TYPE','合规数据包类型','CBAM/EU_BATTERY/EPD/GENERAL'),
  ('APPLY_TYPE','护照申请类型','CBAM/EU_BATTERY/CARBON_FOOTPRINT'),
  ('CALC_METHOD','核算方法','GB_T_32150/GB_T_32151/发电设施指南/ISO14064-1/ISO14067/PAS2050/GHG_PROTOCOL/CBAM/EPD'),
  ('ACTIVITY_TYPE','活动数据类型','ENERGY/MATERIAL/TRANSPORT/PROCESS/WASTE'),
  ('COAL_QUALITY_LIMIT','商品煤质量限值','GB 34169 / GB/T 31356：灰分、硫分、发热量、汞砷磷氯氟限值（600km 加严）'),
  ('GB21522_THRESHOLD','煤矿瓦斯排放阈值','GB 21522-2024：浓度>8% 且流量>10 m³/min 禁止排放（新建 2025-04-01 / 现有 2027-04-01）'),
  ('CBAM_FACTOR_YEAR','CBAM 因子年度表','免费配额比例：2026 年 97.5% 逐年退坡至 2034 年 0');

INSERT INTO `sys_dict_type` (`dict_code`,`dict_name`,`remark`) VALUES
  ('INDUSTRY_TYPE','行业分类','国民经济行业分类'),
  ('PRODUCT_CATEGORY','产品大类','碳足迹核算对象'),
  ('ENERGY_TYPE','能源类型','活动数据能源品种'),
  ('PARTNER_TYPE','伙伴类型','供应商/客户'),
  ('SAMPLE_TYPE','样品类型','化验单样品分类'),
  ('DATA_SOURCE','数据来源','活动数据采集来源');

INSERT INTO `sys_dict_item` (`dict_code`,`item_label`,`item_value`,`sort`,`enabled`) VALUES
  ('INDUSTRY_TYPE','煤炭开采和洗选业','COAL_MINING',1,1),
  ('INDUSTRY_TYPE','新能源材料','NEW_MATERIAL',2,1),
  ('INDUSTRY_TYPE','磷化工','PHOS_CHEM',3,1),
  ('INDUSTRY_TYPE','电解铝','ALUMINUM',4,1),
  ('INDUSTRY_TYPE','钢铁','STEEL',5,1),
  ('INDUSTRY_TYPE','水泥','CEMENT',6,1),
  ('INDUSTRY_TYPE','电力','POWER',7,1),
  ('INDUSTRY_TYPE','氢能','HYDROGEN',8,1),
  ('INDUSTRY_TYPE','焦化','COKING',9,1),
  ('PRODUCT_CATEGORY','原煤','RAW_COAL',1,1),
  ('PRODUCT_CATEGORY','精煤（洗选产品）','CLEAN_COAL',2,1),
  ('PRODUCT_CATEGORY','三元前驱体','NCM_PRECURSOR',3,1),
  ('PRODUCT_CATEGORY','磷酸铁锂正极材料','LFP_CATHODE',4,1),
  ('PRODUCT_CATEGORY','磷酸二铵','DAP',5,1),
  ('PRODUCT_CATEGORY','磷酸一铵','MAP',6,1),
  ('PRODUCT_CATEGORY','原铝锭','ALUMINUM_INGOT',7,1),
  ('PRODUCT_CATEGORY','优特钢棒材','SPECIAL_STEEL',8,1),
  ('PRODUCT_CATEGORY','水泥','CEMENT_PO',9,1),
  ('PRODUCT_CATEGORY','上网电量','GRID_ELECTRICITY',10,1),
  ('PRODUCT_CATEGORY','灰氢','GRAY_HYDROGEN',11,1),
  ('PRODUCT_CATEGORY','焦炭','COKE',12,1),
  ('PRODUCT_CATEGORY','钴酸锂正极材料','LCO_CATHODE',13,1),
  ('TRANSPORT_MODE','公路','ROAD',1,1),
  ('TRANSPORT_MODE','铁路','RAIL',2,1),
  ('TRANSPORT_MODE','水运','SEA',3,1),
  ('TRANSPORT_MODE','航空','AIR',4,1),
  ('CREDIT_LEVEL','AAA','AAA',1,1),
  ('CREDIT_LEVEL','AA','AA',2,1),
  ('CREDIT_LEVEL','A','A',3,1),
  ('CREDIT_LEVEL','B','B',4,1),
  ('PACKAGE_TYPE','CBAM 碳边境调节','CBAM',1,1),
  ('PACKAGE_TYPE','欧盟新电池法案','EU_BATTERY',2,1),
  ('PACKAGE_TYPE','产品环境声明','EPD',3,1),
  ('PACKAGE_TYPE','通用出海合规包','GENERAL',4,1),
  ('APPLY_TYPE','CBAM 碳边境调节','CBAM',1,1),
  ('APPLY_TYPE','欧盟新电池法案','EU_BATTERY',2,1),
  ('APPLY_TYPE','产品碳足迹','CARBON_FOOTPRINT',3,1),
  ('CALC_METHOD','GB/T 32150 工业企业温室气体核算','GB_T_32150',0,1),
  ('CALC_METHOD','GB/T 32151 行业温室气体核算','GB_T_32151',0,1),
  ('CALC_METHOD','发电设施温室气体排放核算指南','POWER_FACILITY_GUIDE',0,1),
  ('CALC_METHOD','ISO 14067','ISO14067',1,1),
  ('CALC_METHOD','PAS 2050','PAS2050',2,1),
  ('CALC_METHOD','GHG Protocol','GHG_PROTOCOL',3,1),
  ('CALC_METHOD','CBAM 过渡期规则','CBAM',4,1),
  ('CALC_METHOD','EPD','EPD',5,1),
  ('ACTIVITY_TYPE','能源消耗','ENERGY',1,1),
  ('ACTIVITY_TYPE','原辅材料','MATERIAL',2,1),
  ('ACTIVITY_TYPE','运输','TRANSPORT',3,1),
  ('ACTIVITY_TYPE','工艺排放','PROCESS',4,1),
  ('ACTIVITY_TYPE','废弃物','WASTE',5,1),
  ('COAL_QUALITY_LIMIT','灰分 Ad：褐煤≤30%，其他≤40%（600 km 以上褐煤≤20%，其他≤30%）','ASH_AD',1,1),
  ('COAL_QUALITY_LIMIT','硫分 St,d：褐煤≤1.5%，其他≤3%（600 km 以上褐煤≤1%，其他≤2%）','SULFUR_ST',2,1),
  ('COAL_QUALITY_LIMIT','发热量 Qnet,ar：褐煤≥16.5 MJ/kg，其他≥18 MJ/kg（600 km 以上）','LHV_MIN',3,1),
  ('COAL_QUALITY_LIMIT','汞 Hg ≤ 0.6 μg/g','HG_LIMIT',4,1),
  ('COAL_QUALITY_LIMIT','砷 As ≤ 80 μg/g','AS_LIMIT',5,1),
  ('COAL_QUALITY_LIMIT','磷 P ≤ 0.15%','P_LIMIT',6,1),
  ('COAL_QUALITY_LIMIT','氯 Cl ≤ 0.30%','CL_LIMIT',7,1),
  ('COAL_QUALITY_LIMIT','氟 F ≤ 200 μg/g','F_LIMIT',8,1),
  ('GB21522_THRESHOLD','瓦斯浓度 > 8%','CH4_CONC_GT_8',1,1),
  ('GB21522_THRESHOLD','抽采纯量 > 10 m³/min','PURE_FLOW_GT_10',2,1),
  ('GB21522_THRESHOLD','新建矿井执行日 2025-04-01','NEW_MINE_DATE',3,1),
  ('GB21522_THRESHOLD','现有矿井执行日 2027-04-01','EXIST_MINE_DATE',4,1),
  ('CBAM_FACTOR_YEAR','2026 年 CBAM 因子 97.5%','CBAM_2026',1,1),
  ('CBAM_FACTOR_YEAR','2027 年 CBAM 因子 95.0%','CBAM_2027',2,1),
  ('CBAM_FACTOR_YEAR','2028 年 CBAM 因子 90.0%','CBAM_2028',3,1),
  ('CBAM_FACTOR_YEAR','2029 年 CBAM 因子 77.5%','CBAM_2029',4,1),
  ('CBAM_FACTOR_YEAR','2030 年 CBAM 因子 51.5%','CBAM_2030',5,1),
  ('CBAM_FACTOR_YEAR','2031 年 CBAM 因子 39.0%','CBAM_2031',6,1),
  ('CBAM_FACTOR_YEAR','2032 年 CBAM 因子 26.5%','CBAM_2032',7,1),
  ('CBAM_FACTOR_YEAR','2033 年 CBAM 因子 14.0%','CBAM_2033',8,1),
  ('CBAM_FACTOR_YEAR','2034 年 CBAM 因子 0%','CBAM_2034',9,1),
  ('ENERGY_TYPE','电力','ELECTRICITY',1,1),
  ('ENERGY_TYPE','原煤','RAW_COAL',2,1),
  ('ENERGY_TYPE','焦炭','COKE',3,1),
  ('ENERGY_TYPE','柴油','DIESEL',4,1),
  ('ENERGY_TYPE','天然气','NATURAL_GAS',5,1),
  ('ENERGY_TYPE','蒸汽','STEAM',6,1),
  ('PARTNER_TYPE','供应商','SUPPLIER',1,1),
  ('PARTNER_TYPE','客户','CUSTOMER',2,1),
  ('SAMPLE_TYPE','原煤','RAW_COAL',1,1),
  ('SAMPLE_TYPE','精煤','CLEAN_COAL',2,1),
  ('SAMPLE_TYPE','碳酸锂','LITHIUM_CARBONATE',3,1),
  ('SAMPLE_TYPE','前驱体','PRECURSOR',4,1),
  ('SAMPLE_TYPE','磷酸二铵','DAP',5,1),
  ('SAMPLE_TYPE','铝液','ALUMINUM_LIQUID',6,1),
  ('DATA_SOURCE','手工填报','MANUAL',1,1),
  ('DATA_SOURCE','抄表','METER',2,1),
  ('DATA_SOURCE','OCR 化验单','OCR',3,1),
  ('DATA_SOURCE','供应链协同','SUPPLY',4,1);

INSERT INTO `sys_config` (`config_key`,`config_value`,`config_desc`,`is_secret`) VALUES
  ('F6_ALERT_THRESHOLD','0.20','初审波动预警阈值（±20%）',0),
  ('F7_CREDIT_STABILITY_WEIGHT','0.25','绿色金融信誉分-稳定性权重',0),
  ('export.hotline','0851-85500088','企业出海合规咨询专线',0),
  ('passport.verify.url','https://qnct.example.gov.cn/verify','碳足迹护照公开验真入口',0),
  ('cbam.eua.price','87.27','EUA 参考价（EUR/t，2026-11-19）',0);

INSERT INTO `emission_factor` (`id`,`factor_code`,`factor_name`,`category`,`factor_value`,`unit`,`scope`,`version`,`source_org`,`owner_org_id`,`data_scope`,`valid_from`,`valid_to`,`status`,`audit_by`,`audit_time`) VALUES
(6001,'EF-ELEC-CN-2022','全国电网平均供电排放因子（2022）','ENERGY',5366.000000,'kgCO2e/万kWh','2','V1.0','生态环境部《2022 年电力二氧化碳排放因子》',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:00:00'),
(6002,'EF-COAL-LHV-2026','原煤（低位发热量法）','ENERGY',1930.000000,'kgCO2e/t','1','V1.0','国家发改委',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:05:00'),
(6003,'EF-DIESEL-2026','柴油燃烧排放','ENERGY',3160.000000,'kgCO2e/t','1','V1.0','IPCC 2006',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:06:00'),
(6004,'EF-GAS-2026','天然气燃烧排放','ENERGY',2162.000000,'kgCO2e/千m3','1','V1.0','IPCC 2006',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:07:00'),
(6005,'EF-COKE-2026','焦炭燃烧排放','ENERGY',2860.000000,'kgCO2e/t','1','V1.0','国家发改委',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:08:00'),
(6006,'EF-LIME-2026','石灰石分解工艺排放','PROCESS',440.000000,'kgCO2e/t','1','V1.0','IPCC 2006',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:09:00'),
(6007,'EF-LI2CO3-2026','碳酸锂（原辅料隐含碳）','MATERIAL',480.000000,'kgCO2e/t','3','V1.0','省级实测',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:10:00'),
(6008,'EF-PHOSACID-2026','磷酸（湿法工艺）','MATERIAL',420.000000,'kgCO2e/t','3','V1.0','省级实测',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:11:00'),
(6009,'EF-AL-ELEC-2026','电解铝工艺排放（含阳极效应 PFC）','PROCESS',650.000000,'kgCO2e/t','1','V1.0','国际铝协',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:12:00'),
(6010,'EF-STEEL-EAF-2026','电弧炉炼钢','PROCESS',420.000000,'kgCO2e/t','1','V1.0','国家发改委',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:13:00'),
(6011,'EF-CLINKER-2026','水泥熟料烧成排放','PROCESS',530.000000,'kgCO2e/t','1','V1.0','生态环境部',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:14:00'),
(6012,'EF-H2-COAL-2026','煤气化制氢工艺排放','PROCESS',9800.000000,'kgCO2e/t','1','V1.0','省级实测',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:15:00'),
(6013,'EF-TRUCK-2026','公路货运（重卡柴油）','TRANSPORT',0.078000,'kgCO2e/t·km','3','V1.0','CCaNN 交通因子',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:16:00'),
(6014,'EF-RAIL-2026','铁路货运','TRANSPORT',0.036000,'kgCO2e/t·km','3','V1.0','中国国家铁路集团',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:17:00'),
(6015,'EF-SEA-2026','远洋水运','TRANSPORT',0.012000,'kgCO2e/t·km','3','V1.0','IMO',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:18:00'),
(6016,'EF-AIR-2026','航空货运','TRANSPORT',0.602000,'kgCO2e/t·km','3','V1.0','ICAO',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:19:00');

UPDATE `emission_factor` SET `factor_year`=2022, `geo_scope`='NATIONAL' WHERE `id`=6001;

UPDATE `emission_factor` SET `factor_year`=2026, `geo_scope`='NATIONAL' WHERE `id` BETWEEN 6002 AND 6016;

INSERT INTO `emission_factor` (`id`,`factor_code`,`factor_name`,`category`,`factor_value`,`unit`,`scope`,`factor_year`,`geo_scope`,`version`,`source_org`,`owner_org_id`,`data_scope`,`valid_from`,`valid_to`,`status`,`audit_by`,`audit_time`) VALUES
  (6019,'EF-ELEC-GZ-2026','贵州省电网平均供电排放因子（2025 实测）','ENERGY',5703.000000,'kgCO2e/万kWh','2',2025,'PROVINCE_GZ','V1.0','贵州省生态环境厅',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:00:00');
