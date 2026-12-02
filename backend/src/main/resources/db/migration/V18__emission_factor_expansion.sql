-- ============================================================================
-- Flyway Migration: V18__emission_factor_expansion
-- 日期: 2026-12-02
-- 目的: P2-8 排放因子扩充（参考数据，非 demo 数据）
-- 来源:
--   - IPCC《2006 年国家温室气体清单指南》Volume 2 Energy（2019 修订版）缺省 CO2 因子
--   - IPCC AR5 (2014) 100 年全球变暖潜势（GWP100）
-- 计算口径: tCO2/t = EF(kg/TJ) × NCV(TJ/t) ÷ 1000
--   汽油 69,300×0.0443；煤油 71,900×0.0438；燃料油 77,400×0.0404；LPG 63,100×0.0473
--   原油 73,300×0.0423；石脑油 73,300×0.0445；石油焦 102,100×0.0325
--   无烟煤 98,300×0.0267；烟煤 94,600×0.0258；次烟煤 96,100×0.0189；褐煤 101,000×0.0119
--   焦炉煤气 44,400×0.0173；高炉煤气 260,000×0.0033；转炉煤气 180,000×0.0079（单位：千 m³）
-- 说明: 既有 19 条平台因子保持不动；本迁移新增 19 条（能源 14 + F-gas 5），合计 38 条。
--       因子为参考数据，不随 demo 清理（cleanup_demo_data.sql 保留平台因子）。
-- ============================================================================

INSERT INTO `emission_factor`
  (`factor_code`,`factor_name`,`category`,`factor_value`,`unit`,`scope`,`factor_year`,`geo_scope`,
   `version`,`source_org`,`owner_org_id`,`data_scope`,`valid_from`,`status`,`audit_by`,`audit_time`) VALUES
-- 液体燃料（kgCO2e/t）
('EF-GASOLINE-2026','汽油燃烧排放','ENERGY',3070.000000,'kgCO2e/t','1',2026,'NATIONAL','V2026-IPCC','IPCC 2006 清单指南 Vol.2（2019修订）缺省值',NULL,'PLATFORM','2026-01-01','EFFECTIVE',1,NOW()),
('EF-KEROSENE-2026','煤油燃烧排放','ENERGY',3149.220000,'kgCO2e/t','1',2026,'NATIONAL','V2026-IPCC','IPCC 2006 清单指南 Vol.2（2019修订）缺省值',NULL,'PLATFORM','2026-01-01','EFFECTIVE',1,NOW()),
('EF-FUELOIL-2026','燃料油燃烧排放','ENERGY',3126.960000,'kgCO2e/t','1',2026,'NATIONAL','V2026-IPCC','IPCC 2006 清单指南 Vol.2（2019修订）缺省值',NULL,'PLATFORM','2026-01-01','EFFECTIVE',1,NOW()),
('EF-LPG-2026','液化石油气（LPG）燃烧排放','ENERGY',2984.630000,'kgCO2e/t','1',2026,'NATIONAL','V2026-IPCC','IPCC 2006 清单指南 Vol.2（2019修订）缺省值',NULL,'PLATFORM','2026-01-01','EFFECTIVE',1,NOW()),
('EF-CRUDE-2026','原油燃烧排放','ENERGY',3100.590000,'kgCO2e/t','1',2026,'NATIONAL','V2026-IPCC','IPCC 2006 清单指南 Vol.2（2019修订）缺省值',NULL,'PLATFORM','2026-01-01','EFFECTIVE',1,NOW()),
('EF-NAPHTHA-2026','石脑油燃烧排放','ENERGY',3261.850000,'kgCO2e/t','1',2026,'NATIONAL','V2026-IPCC','IPCC 2006 清单指南 Vol.2（2019修订）缺省值',NULL,'PLATFORM','2026-01-01','EFFECTIVE',1,NOW()),
('EF-PETCOKE-2026','石油焦燃烧排放','ENERGY',3318.250000,'kgCO2e/t','1',2026,'NATIONAL','V2026-IPCC','IPCC 2006 清单指南 Vol.2（2019修订）缺省值',NULL,'PLATFORM','2026-01-01','EFFECTIVE',1,NOW()),
-- 煤种细分（kgCO2e/t）
('EF-ANTHRACITE-2026','无烟煤燃烧排放','ENERGY',2624.610000,'kgCO2e/t','1',2026,'NATIONAL','V2026-IPCC','IPCC 2006 清单指南 Vol.2（2019修订）缺省值',NULL,'PLATFORM','2026-01-01','EFFECTIVE',1,NOW()),
('EF-BITUMINOUS-2026','烟煤燃烧排放','ENERGY',2440.680000,'kgCO2e/t','1',2026,'NATIONAL','V2026-IPCC','IPCC 2006 清单指南 Vol.2（2019修订）缺省值',NULL,'PLATFORM','2026-01-01','EFFECTIVE',1,NOW()),
('EF-SUBBITUMINOUS-2026','次烟煤燃烧排放','ENERGY',1816.290000,'kgCO2e/t','1',2026,'NATIONAL','V2026-IPCC','IPCC 2006 清单指南 Vol.2（2019修订）缺省值',NULL,'PLATFORM','2026-01-01','EFFECTIVE',1,NOW()),
('EF-LIGNITE-2026','褐煤燃烧排放','ENERGY',1201.900000,'kgCO2e/t','1',2026,'NATIONAL','V2026-IPCC','IPCC 2006 清单指南 Vol.2（2019修订）缺省值',NULL,'PLATFORM','2026-01-01','EFFECTIVE',1,NOW()),
-- 副产煤气（kgCO2e/千m³）
('EF-COG-2026','焦炉煤气燃烧排放','ENERGY',768.120000,'kgCO2e/千m³','1',2026,'NATIONAL','V2026-IPCC','IPCC 2006 清单指南 Vol.2（2019修订）缺省值',NULL,'PLATFORM','2026-01-01','EFFECTIVE',1,NOW()),
('EF-BFG-2026','高炉煤气燃烧排放','ENERGY',858.000000,'kgCO2e/千m³','1',2026,'NATIONAL','V2026-IPCC','IPCC 2006 清单指南 Vol.2（2019修订）缺省值',NULL,'PLATFORM','2026-01-01','EFFECTIVE',1,NOW()),
('EF-BOFG-2026','转炉煤气燃烧排放','ENERGY',1422.000000,'kgCO2e/千m³','1',2026,'NATIONAL','V2026-IPCC','IPCC 2006 清单指南 Vol.2（2019修订）缺省值',NULL,'PLATFORM','2026-01-01','EFFECTIVE',1,NOW()),
-- 制冷剂/F-gas（kgCO2e/kg，AR5 GWP100；用于逸散排放核算）
('EF-FGAS-SF6','六氟化硫（SF6）逸散','PROCESS',23500.000000,'kgCO2e/kg','1',2026,'NATIONAL','V2026-AR5','IPCC AR5 (2014) GWP100',NULL,'PLATFORM','2026-01-01','EFFECTIVE',1,NOW()),
('EF-FGAS-HFC134A','制冷剂 HFC-134a 逸散','PROCESS',1430.000000,'kgCO2e/kg','1',2026,'NATIONAL','V2026-AR5','IPCC AR5 (2014) GWP100',NULL,'PLATFORM','2026-01-01','EFFECTIVE',1,NOW()),
('EF-FGAS-HFC32','制冷剂 HFC-32 逸散','PROCESS',677.000000,'kgCO2e/kg','1',2026,'NATIONAL','V2026-AR5','IPCC AR5 (2014) GWP100',NULL,'PLATFORM','2026-01-01','EFFECTIVE',1,NOW()),
('EF-FGAS-R410A','制冷剂 R410A 逸散','PROCESS',2088.000000,'kgCO2e/kg','1',2026,'NATIONAL','V2026-AR5','IPCC AR5 (2014) GWP100（混合制冷剂）',NULL,'PLATFORM','2026-01-01','EFFECTIVE',1,NOW()),
('EF-FGAS-R404A','制冷剂 R404A 逸散','PROCESS',3943.000000,'kgCO2e/kg','1',2026,'NATIONAL','V2026-AR5','IPCC AR5 (2014) GWP100（混合制冷剂）',NULL,'PLATFORM','2026-01-01','EFFECTIVE',1,NOW());
