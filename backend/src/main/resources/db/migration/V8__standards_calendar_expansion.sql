-- ============================================================================
-- Flyway Migration: V8__standards_calendar_expansion
-- 日期: 2026-12-02
-- 目的: 可持续优化方案路线图第一/二阶段落地
--   1) 方法学库补全（ISO 14064/14067/14068、IPCC、省级清单指南、CCER 方法学等）
--   2) 政策库补全（部门规章 19 号令、登记交易结算规则、CBAM 过渡期实施条例）
--   3) 合规日历补全（CBAM 年度申报、省级配合核查、能源计量自查、可持续报告披露）
--   4) 履约对账参考价 sys_config（carbonaccount.cea_price_yuan，默认 90 元/tCO2e）
-- 注: 编号/名称均来自公开可查的真实标准与文件；不确定的发布日期留空，不臆造。
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. 方法学库补全（uk_method_code 幂等）
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `methodology_library` (`code`,`title`,`category`,`industry`,`publish_date`,`effective_date`,`summary`,`source`) VALUES
('GB/T 2589-2020','综合能耗计算通则','GENERAL',NULL,NULL,NULL,'规定综合能耗的计算原则、折算方法与换算基准（当量值/等价值），是能耗与碳排放核算共用的基础标准。','国家标准化管理委员会'),
('GB 17167-2006','用能单位能源计量器具配备和管理通则','GENERAL',NULL,NULL,NULL,'规定用能单位能源计量器具的配备与管理要求，支撑活动数据可测量、可核查，是 MRV 数据质量的基础依据。','国家标准化管理委员会'),
('ISO 14064-1:2018','温室气体 第1部分：组织层次温室气体排放与移除量量化及报告规范','GENERAL',NULL,NULL,NULL,'组织层面温室气体清单的量化、报告与改进要求，是企业碳盘查的国际通行标准。','国际标准化组织 ISO'),
('ISO 14064-2:2019','温室气体 第2部分：项目层次温室气体减排量或移除增加量的量化、监测与报告规范','GENERAL',NULL,NULL,NULL,'项目层面减排量的基准线设定、量化、监测与报告要求，适用于技改减排与 CCER 类项目测算。','国际标准化组织 ISO'),
('ISO 14064-3:2019','温室气体 第3部分：温室气体声明审定与核查的验证规范','GENERAL',NULL,NULL,NULL,'第三方机构开展温室气体声明审定与核查的过程要求，是核查机构作业的依据。','国际标准化组织 ISO'),
('ISO 14067:2018','温室气体 产品碳足迹 量化要求与指南','FOOTPRINT',NULL,NULL,NULL,'产品碳足迹量化研究的原则、要求与指南，与 GB/T 24067-2024 衔接用于产品足迹与护照核算。','国际标准化组织 ISO'),
('ISO 14068-1:2023','气候变化管理 向净零转型 第1部分：碳中和','GENERAL',NULL,NULL,NULL,'规定通过减排、移除与碳信用的组合实现并宣称碳中和的框架与优先次序，规范碳中和声明。','国际标准化组织 ISO'),
('IPCC 2006','2006 年 IPCC 国家温室气体清单指南','GENERAL',NULL,NULL,NULL,'国家与省级温室气体清单编制的国际方法学基线，缺省排放因子与 GWP 取值来源。','政府间气候变化专门委员会 IPCC'),
('IPCC 2019 修订版','2006 年 IPCC 国家温室气体清单指南 2019 修订版','GENERAL',NULL,NULL,NULL,'对 2006 版清单指南的细化修订，更新多个行业的缺省排放因子与计算方法。','政府间气候变化专门委员会 IPCC'),
('发改办气候〔2011〕1041号','省级温室气体清单编制指南（试行）','GENERAL',NULL,NULL,NULL,'规定省级能源活动、工业生产、农业、土地利用与废弃物处理五大领域清单编制方法，省级口径核算依据。','国家发展和改革委员会办公厅'),
('GB/T 51366-2019','建筑碳排放计算标准','INDUSTRY','建筑',NULL,NULL,'规定建筑物化与运行阶段碳排放的计算方法与边界，支撑建筑领域碳核算与披露。','国家标准化管理委员会'),
('CCER-方法学-2023','温室气体自愿减排项目方法学（第一批）','GENERAL',NULL,NULL,NULL,'生态环境部发布的第一批 CCER 方法学：造林碳汇、并网光热发电、并网海上风力发电、红树林营造，规范自愿减排项目减排量核算。','生态环境部');

-- ----------------------------------------------------------------------------
-- 2. 政策库补全（uk_policy_no 幂等）
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `policy_document` (`doc_no`,`title`,`issuer`,`publish_date`,`effective_date`,`category`,`summary`,`source_url`) VALUES
('生态环境部令第19号','碳排放权交易管理办法（试行）','生态环境部','2020-12-31','2021-02-01','MARKET','全国碳市场首部部门规章，明确重点排放单位确定、配额分配、清缴与核查基本制度，《碳排放权交易管理暂行条例》出台前的运行依据。','https://www.mee.gov.cn/'),
('环办气候〔2021〕','碳排放权登记管理规则（试行）等三项规则','生态环境部',NULL,NULL,'MARKET','含登记、交易、结算三项管理规则（试行），规定全国碳市场注册登记机构与交易机构的业务规则框架。','https://www.mee.gov.cn/'),
('Regulation (EU) 2023/1773','欧盟碳边境调节机制过渡期实施条例','欧盟委员会','2023-08-17','2023-10-01','CBAM','细化 CBAM 过渡期（2023-10 起）申报义务、隐含排放计算方法与默认值使用规则，与 2023/956 框架条例配套。','https://eur-lex.europa.eu/eli/reg_impl/2023/1773/oj');

-- ----------------------------------------------------------------------------
-- 3. 合规日历补全（无唯一键，按标题防重）
-- ----------------------------------------------------------------------------
INSERT INTO `compliance_calendar` (`title`,`period_type`,`deadline_md`,`applicable_to`,`basis`,`description`,`source_type`)
SELECT 'CBAM 年度申报（正式期）','ANNUAL','按欧盟年度通知','对欧出口钢铁/铝/水泥/化肥/电力/氢的企业','Regulation (EU) 2023/956 及其修订条例','2026 年起进入正式征收期，首次正式期申报按修订条例安排于 2027 年提交（覆盖 2026 年进口）；每年具体截止日以欧盟委员会通知为准。','POLICY'
WHERE NOT EXISTS (SELECT 1 FROM `compliance_calendar` WHERE `title`='CBAM 年度申报（正式期）');

INSERT INTO `compliance_calendar` (`title`,`period_type`,`deadline_md`,`applicable_to`,`basis`,`description`,`source_type`)
SELECT '省级年度报告核查配合','ANNUAL','05-31','贵州省重点排放单位','贵州省生态环境厅年度碳市场工作通知','按省级年度通知配合完成排放报告省级核查，提交支撑材料与现场配合。','POLICY'
WHERE NOT EXISTS (SELECT 1 FROM `compliance_calendar` WHERE `title`='省级年度报告核查配合');

INSERT INTO `compliance_calendar` (`title`,`period_type`,`deadline_md`,`applicable_to`,`basis`,`description`,`source_type`)
SELECT '能源计量与数据质量季度自查','QUARTERLY','季度末 10 日内','重点排放单位','GB 17167-2006 及月度存证规则','对照能源计量器具配备要求开展数据质量自查，保障活动数据可测量、可追溯。','PLATFORM'
WHERE NOT EXISTS (SELECT 1 FROM `compliance_calendar` WHERE `title`='能源计量与数据质量季度自查');

INSERT INTO `compliance_calendar` (`title`,`period_type`,`deadline_md`,`applicable_to`,`basis`,`description`,`source_type`)
SELECT '上市公司可持续发展报告披露','ANNUAL','04-30','纳入强制披露范围的上市公司','沪深北交易所《上市公司可持续发展报告指引》','随年度报告同步披露可持续发展（ESG）报告，环境维度需包含碳排放相关披露内容。','POLICY'
WHERE NOT EXISTS (SELECT 1 FROM `compliance_calendar` WHERE `title`='上市公司可持续发展报告披露');

-- ----------------------------------------------------------------------------
-- 4. 履约对账参考价配置（CarbonAccountController /reconcile 读取）
-- ----------------------------------------------------------------------------
INSERT INTO `sys_config` (`config_key`,`config_value`,`config_desc`,`is_secret`)
SELECT 'carbonaccount.cea_price_yuan','90','全国碳市场 CEA 参考价（元/tCO2e），履约对账与购入成本测算用',0
WHERE NOT EXISTS (SELECT 1 FROM `sys_config` WHERE `config_key`='carbonaccount.cea_price_yuan');
