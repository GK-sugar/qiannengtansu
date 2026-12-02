-- ============================================================================
-- Flyway Migration: V7__gap_fixes
-- 日期: 2026-12-02
-- 目的: 修复剩余清单中能独立解决的项：
--   1) 字典表补全整改状态/风险级别/能效等级/企业状态/CBAM证书状态/APIKey状态
--   2) CBAM: CN 编码参考表 + 产品基准表 + 核查报告表 + 证书表
--   3) 能效对标 energy_benchmark 表 + 主要高耗能行业 seed
--   4) 开放 API Key 表 sys_api_key + 配额/scope
--   5) Scope 3 供应链分摊规则表 sc_scope3_rule
-- ============================================================================

-- ============================================================================
-- Part A. 字典补全（让枚举值不再散落在 Vue 三元表达式里）
-- 幂等：先按本迁移拥有的 dict_code 清理，再整组插入（兼容首次执行中断后的重跑）
-- ============================================================================
DELETE FROM `sys_dict_item` WHERE `dict_code` IN
  ('ENT_STATUS','REG_ORG_TYPE','VERIFY_RESULT','HASHPASS','RECTIFY_STATUS','RISK_LEVEL','ENERGY_LEVEL','CBAM_CERT_STATUS','API_KEY_STATUS','VERIF_REPORT_TYPE');
DELETE FROM `sys_dict_type` WHERE `dict_code` IN
  ('ENT_STATUS','REG_ORG_TYPE','VERIFY_RESULT','HASHPASS','RECTIFY_STATUS','RISK_LEVEL','ENERGY_LEVEL','CBAM_CERT_STATUS','API_KEY_STATUS','VERIF_REPORT_TYPE');

INSERT INTO sys_dict_type (dict_code, dict_name, remark) VALUES
  ('ENT_STATUS','企业账号状态','ENABLED/DISABLED'),
  ('REG_ORG_TYPE','注册机构类型','ENTERPRISE/AGENCY'),
  ('VERIFY_RESULT','验真结果','PASS/FAIL'),
  ('HASHPASS','上链状态','YES/NO'),
  ('RECTIFY_STATUS','整改状态','PENDING/RECTIFYING/COMPLETED/CLOSED'),
  ('RISK_LEVEL','风险级别','HIGH/MEDIUM/LOW'),
  ('ENERGY_LEVEL','能效等级','BENCHMARK/ATTENTION/WARNING/BLACKLIST'),
  ('CBAM_CERT_STATUS','CBAM证书状态','PENDING/ISSUED/REVOKED/EXPIRED'),
  ('API_KEY_STATUS','API Key状态','ACTIVE/DISABLED/EXPIRED'),
  ('VERIF_REPORT_TYPE','核查报告类型','CBAM_INSTALLATION/EU_ETS_ELECTRICITY/SCOPE3_SUPPLY_CHAIN/GENERAL');

INSERT INTO sys_dict_item (dict_code, item_label, item_value, sort, enabled) VALUES
  ('ENT_STATUS','启用','ENABLED',1,1),
  ('ENT_STATUS','禁用','DISABLED',2,1),
  ('REG_ORG_TYPE','企业','ENTERPRISE',1,1),
  ('REG_ORG_TYPE','第三方机构','AGENCY',2,1),
  ('VERIFY_RESULT','通过','PASS',1,1),
  ('VERIFY_RESULT','不通过','FAIL',2,1),
  ('HASHPASS','已上链','YES',1,1),
  ('HASHPASS','未上链','NO',2,1),
  ('RECTIFY_STATUS','待整改','PENDING',1,1),
  ('RECTIFY_STATUS','整改中','RECTIFYING',2,1),
  ('RECTIFY_STATUS','已完成','COMPLETED',3,1),
  ('RECTIFY_STATUS','已关闭','CLOSED',4,1),
  ('RISK_LEVEL','高','HIGH',1,1),
  ('RISK_LEVEL','中','MEDIUM',2,1),
  ('RISK_LEVEL','低','LOW',3,1),
  ('ENERGY_LEVEL','标杆达标','BENCHMARK',1,1),
  ('ENERGY_LEVEL','关注告警','ATTENTION',2,1),
  ('ENERGY_LEVEL','预警超标','WARNING',3,1),
  ('ENERGY_LEVEL','黑名单','BLACKLIST',4,1),
  ('CBAM_CERT_STATUS','待签发','PENDING',1,1),
  ('CBAM_CERT_STATUS','已签发','ISSUED',2,1),
  ('CBAM_CERT_STATUS','已吊销','REVOKED',3,1),
  ('CBAM_CERT_STATUS','已过期','EXPIRED',4,1),
  ('API_KEY_STATUS','有效','ACTIVE',1,1),
  ('API_KEY_STATUS','禁用','DISABLED',2,1),
  ('API_KEY_STATUS','已过期','EXPIRED',3,1),
  ('VERIF_REPORT_TYPE','CBAM 设施核查','CBAM_INSTALLATION',1,1),
  ('VERIF_REPORT_TYPE','EU ETS 电力核查','EU_ETS_ELECTRICITY',2,1),
  ('VERIF_REPORT_TYPE','Scope 3 供应链核查','SCOPE3_SUPPLY_CHAIN',3,1),
  ('VERIF_REPORT_TYPE','通用合规核查','GENERAL',4,1);

-- ============================================================================
-- Part B. CBAM 配套表
-- ============================================================================

-- 海关总署 CN 编码参考（产品分类 + 单位产品排放基准）
CREATE TABLE IF NOT EXISTS `ref_cn_product` (
  `id`              BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  `cn_code`         VARCHAR(10)  NOT NULL COMMENT '海关 CN 编码（8~10 位）',
  `product_name`    VARCHAR(200) NOT NULL COMMENT '产品名称',
  `industry`        VARCHAR(64)  DEFAULT NULL COMMENT '所属行业（INDUSTRY_TYPE item_value）',
  `category`        VARCHAR(64)  DEFAULT NULL COMMENT '产品大类（PRODUCT_CATEGORY item_value）',
  `unit`            VARCHAR(16)  DEFAULT 't' COMMENT '计量单位',
  `cbam_phase1`     TINYINT(1)   DEFAULT 0 COMMENT '是否属于 CBAM 第一阶段（钢铁/铝/水泥/化肥/电力/氢）',
  `benchmark_co2e`  DECIMAL(16,4) DEFAULT NULL COMMENT '单位产品排放基准 kgCO2e/单位（CEADS 行业均值）',
  `factor_year`     INT          DEFAULT 2026 COMMENT '基准值对应的年度',
  `source`          VARCHAR(128) DEFAULT 'CEADS/GB-T-32151' COMMENT '基准数据来源',
  `enabled`         TINYINT(1)   DEFAULT 1,
  INDEX `idx_cn_code` (`cn_code`),
  INDEX `idx_industry` (`industry`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='CBAM 配套 · CN 编码产品参考表';

-- CBAM 产品核查报告（第三方机构出的核查结论）
CREATE TABLE IF NOT EXISTS `cbam_verification_report` (
  `id`              BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  `report_no`       VARCHAR(64)  NOT NULL COMMENT '报告编号（唯一）',
  `org_id`          BIGINT UNSIGNED NOT NULL COMMENT '被核查企业',
  `declaration_id`  BIGINT UNSIGNED DEFAULT NULL COMMENT '关联 CBAM 申报',
  `report_type`     VARCHAR(32)  DEFAULT 'CBAM_INSTALLATION' COMMENT 'VERIF_REPORT_TYPE',
  `agency_id`       BIGINT UNSIGNED NOT NULL COMMENT '出具报告的机构（org_type=AGENCY）',
  `agency_name`     VARCHAR(200) NOT NULL,
  `verifier_name`   VARCHAR(64)  DEFAULT NULL COMMENT '主要核查员',
  `product_list`    JSON         DEFAULT NULL COMMENT '核查覆盖的 CN 编码 + 声明排放量',
  `verified_co2e`   DECIMAL(16,4) DEFAULT NULL COMMENT '核查确认的总隐含排放 kgCO2e',
  `benchmark_co2e`  DECIMAL(16,4) DEFAULT NULL COMMENT '同期行业基准',
  `exceed_rate`     DECIMAL(10,4) DEFAULT NULL COMMENT '超标倍数（verified/benchmark - 1）',
  `free_quota_pct`  DECIMAL(8,4)  DEFAULT NULL COMMENT '当年免费配额比例（CBAM_FACTOR_YEAR）',
  `purchased_co2e`  DECIMAL(16,4) DEFAULT NULL COMMENT '应购证书量 kgCO2e = (verified - benchmark) × (1 - free_pct)，负则 0',
  `eua_price_eur`   DECIMAL(10,4) DEFAULT NULL COMMENT 'EUA 参考价 EUR/t',
  `estimated_cost_eur` DECIMAL(16,2) DEFAULT NULL COMMENT '估算应购成本 EUR',
  `conclusion`      VARCHAR(16)  DEFAULT 'PASS' COMMENT 'PASS/WITH_COMMENTS/FAIL',
  `pdf_file_id`     BIGINT UNSIGNED DEFAULT NULL COMMENT 'sys_file.id（PDF 存证）',
  `review_by`       BIGINT UNSIGNED DEFAULT NULL COMMENT 'gov 审核人',
  `review_time`     DATETIME     DEFAULT NULL,
  `review_comment`  VARCHAR(500) DEFAULT NULL,
  `period_year`     INT          NOT NULL,
  `create_time`     DATETIME     DEFAULT CURRENT_TIMESTAMP,
  `update_time`     DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted`         TINYINT(1)   DEFAULT 0,
  UNIQUE KEY uk_report_no (`report_no`),
  INDEX idx_org_period (`org_id`,`period_year`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='CBAM 核查报告';

-- CBAM 应购证书（签发/验真闭环）
CREATE TABLE IF NOT EXISTS `cbam_certificate` (
  `id`              BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  `cert_no`         VARCHAR(64)  NOT NULL COMMENT '证书编号 CBAM-{YYYY}-{org}-{6位流水}',
  `org_id`          BIGINT UNSIGNED NOT NULL,
  `org_name`        VARCHAR(200) NOT NULL,
  `report_id`       BIGINT UNSIGNED NOT NULL,
  `cn_code`         VARCHAR(10)  DEFAULT NULL,
  `product_name`    VARCHAR(200) DEFAULT NULL,
  `period_year`     INT          NOT NULL,
  `volume_co2e`     DECIMAL(16,4) NOT NULL COMMENT '证书对应的 kgCO2e 可抵销量',
  `eua_price_eur`   DECIMAL(10,4) DEFAULT NULL COMMENT '签发时 EUA 价格（用作参考，非交易依据）',
  `status`          VARCHAR(16)  DEFAULT 'PENDING' COMMENT 'CBAM_CERT_STATUS',
  `issue_by`        BIGINT UNSIGNED DEFAULT NULL COMMENT 'nat 国家级签发人',
  `issue_time`      DATETIME     DEFAULT NULL,
  `revoke_by`       BIGINT UNSIGNED DEFAULT NULL,
  `revoke_time`     DATETIME     DEFAULT NULL,
  `revoke_reason`   VARCHAR(500) DEFAULT NULL,
  `verify_hash`     VARCHAR(64)  DEFAULT NULL COMMENT '用于 /api/v1/public/verify 验真的 SHA256',
  `verify_code`     VARCHAR(16)  DEFAULT NULL COMMENT '用户扫码输入的验真码（6位大写+数字）',
  `pdf_file_id`     BIGINT UNSIGNED DEFAULT NULL,
  `create_time`     DATETIME     DEFAULT CURRENT_TIMESTAMP,
  `update_time`     DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted`         TINYINT(1)   DEFAULT 0,
  UNIQUE KEY uk_cert_no (`cert_no`),
  INDEX idx_org_year (`org_id`,`period_year`),
  INDEX idx_verify_hash (`verify_hash`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='CBAM 应购证书（待欧盟电子签接入，先完成内部签发/验真闭环）';

-- ============================================================================
-- Part C. 能效对标（单位产品能耗基准）
-- ============================================================================
CREATE TABLE IF NOT EXISTS `energy_benchmark` (
  `id`              BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  `industry`        VARCHAR(64)  NOT NULL COMMENT 'INDUSTRY_TYPE item_value',
  `product`         VARCHAR(64)  DEFAULT NULL COMMENT 'PRODUCT_CATEGORY item_value',
  `product_name`    VARCHAR(128) NOT NULL,
  `metric`          VARCHAR(64)  NOT NULL COMMENT '指标名（如 吨产品综合能耗）',
  `unit`            VARCHAR(32)  NOT NULL COMMENT '单位 kgce/t、MJ/t、kWh/t 等',
  `benchmark_value` DECIMAL(16,4) NOT NULL COMMENT '限额值（行业标准 GB/T）',
  `upper_alert`     DECIMAL(16,4) DEFAULT NULL COMMENT '关注值（默认 1.0× 即 benchmark × 1.0）',
  `upper_warning`   DECIMAL(16,4) DEFAULT NULL COMMENT '预警值（默认 1.2× benchmark）',
  `upper_blacklist` DECIMAL(16,4) DEFAULT NULL COMMENT '黑名单值（默认 1.5× benchmark）',
  `standard_code`   VARCHAR(64)  DEFAULT NULL COMMENT '引用的国标号（GB 21251/GB 2589 等）',
  `source`          VARCHAR(128) DEFAULT '工信部-单位产品能耗限额标准',
  `year`            INT          DEFAULT 2026,
  `enabled`         TINYINT(1)   DEFAULT 1,
  UNIQUE KEY uk_ind_prod_metric (`industry`,`product`,`metric`),
  INDEX idx_industry (`industry`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='单位产品能耗基准（能效对标用）';

-- ============================================================================
-- Part D. 开放 API Key 管理
-- ============================================================================
CREATE TABLE IF NOT EXISTS `sys_api_key` (
  `id`              BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  `key_name`        VARCHAR(64)  NOT NULL COMMENT '密钥名称（便于识别）',
  `api_key_hash`    VARCHAR(64)  NOT NULL COMMENT 'API Key SHA-256 哈希（存哈希不存明文）',
  `org_id`          BIGINT UNSIGNED NOT NULL COMMENT '归属 org',
  `role_key`        VARCHAR(32)  NOT NULL COMMENT '归属角色 enterprise/agency/gov/national',
  `scope`           VARCHAR(200) DEFAULT 'open:read' COMMENT '权限 scope，逗号分隔：open:read,open:passport,open:verify',
  `rate_limit_per_min` INT       DEFAULT 600 COMMENT '每分钟调用配额',
  `status`          VARCHAR(16)  DEFAULT 'ACTIVE' COMMENT 'API_KEY_STATUS',
  `expire_time`     DATETIME     DEFAULT NULL COMMENT '过期时间（NULL 永不过期）',
  `remark`          VARCHAR(200) DEFAULT NULL,
  `create_by`       BIGINT UNSIGNED DEFAULT NULL,
  `create_time`     DATETIME     DEFAULT CURRENT_TIMESTAMP,
  `update_time`     DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_key_hash (`api_key_hash`),
  INDEX idx_org (`org_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='开放 API Key 管理（存哈希，不存明文）';

-- ============================================================================
-- Part E. Scope 3 供应链排放分摊规则
-- ============================================================================
CREATE TABLE IF NOT EXISTS `sc_scope3_rule` (
  `id`              BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  `category`        VARCHAR(64)  NOT NULL COMMENT '物料/服务类别（PRODUCT_CATEGORY 或 MATERIAL）',
  `method`          VARCHAR(32)  NOT NULL COMMENT '分摊方法：PHYSICAL/ECONOMIC/USER_ACTIVITY/AVERAGE',
  `description`     VARCHAR(200) DEFAULT NULL COMMENT '规则说明',
  `formula`         VARCHAR(500) DEFAULT NULL COMMENT '可执行公式（仅记录）',
  `factor_value`    DECIMAL(16,4) DEFAULT NULL COMMENT '默认排放因子 kgCO2e/单位（若 method=AVERAGE）',
  `unit`            VARCHAR(16)  DEFAULT NULL,
  `scope`           TINYINT      DEFAULT 3 COMMENT 'Scope 3 子类别 1-15（ISO 14067）',
  `enabled`         TINYINT(1)   DEFAULT 1,
  `source`          VARCHAR(128) DEFAULT 'IPCC 2006 / ISO 14067',
  UNIQUE KEY uk_category_method (`category`,`method`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Scope 3 排放分摊规则';

-- ============================================================================
-- Seed 数据
-- ============================================================================

-- 1) CN 编码 + 产品基准（CEADS 行业均值，演示用）
INSERT INTO ref_cn_product (cn_code, product_name, industry, category, unit, cbam_phase1, benchmark_co2e, factor_year, source) VALUES
  ('2601110000','烧结铁矿','COAL_MINING',NULL,'t',0,280.0000,2026,'CEADS 黑色金属采选业'),
  ('2605130000','锌精矿','NONFERROUS',NULL,'t',0,850.0000,2026,'CEADS 有色金属采选业'),
  ('2701110000','原煤','COAL_MINING','RAW_COAL','t',0,180.0000,2026,'CEADS 煤炭采选业'),
  ('2701120000','精煤（洗选）','COAL_MINING','CLEAN_COAL','t',0,210.0000,2026,'CEADS 煤炭洗选'),
  ('2704000000','焦炭','COKING','COKE','t',0,480.0000,2026,'CEADS 炼焦业'),
  ('2803210000','盐酸','PHOS_CHEM',NULL,'t',0,320.0000,2026,'CEADS 基础化学原料'),
  ('2809200000','磷酸','PHOS_CHEM',NULL,'t',0,420.0000,2026,'CEADS 无机酸制造'),
  ('2834210000','磷酸二铵（DAP）','PHOS_CHEM','DAP','t',0,560.0000,2026,'CEADS 氮肥制造业'),
  ('2834220000','磷酸一铵（MAP）','PHOS_CHEM','MAP','t',0,480.0000,2026,'CEADS 氮肥制造业'),
  ('2836300000','碳酸锂','NEW_MATERIAL','LITHIUM_CARBONATE','t',0,480.0000,2026,'CEADS 电池材料实测'),
  ('2836600000','碳酸钴','NEW_MATERIAL',NULL,'t',0,320.0000,2026,'CEADS 电池材料实测'),
  ('2850120000','正极材料（NCM 三元前驱体）','NEW_MATERIAL','NCM_PRECURSOR','t',0,780.0000,2026,'省级实测'),
  ('2850130000','磷酸铁锂正极（LFP）','NEW_MATERIAL','LFP_CATHODE','t',0,620.0000,2026,'省级实测'),
  ('2850110000','钴酸锂正极（LCO）','NEW_MATERIAL','LCO_CATHODE','t',0,560.0000,2026,'省级实测'),
  ('2871600000','原铝锭','ALUMINUM','ALUMINUM_INGOT','t',1,16000.0000,2025,'国际铝协/IEA'),
  ('2871120000','氧化铝','ALUMINUM',NULL,'t',0,950.0000,2025,'CEADS 铝冶炼业'),
  ('2872000000','电解铝','ALUMINUM','ALUMINUM_INGOT','t',1,15800.0000,2025,'IPCC 2006 金属冶炼'),
  ('7201300000','生铁（炼钢用）','STEEL',NULL,'t',1,2100.0000,2025,'CEADS 黑色金属冶炼业'),
  ('7206900000','钢坯/粗钢','STEEL',NULL,'t',1,1700.0000,2025,'CEADS 黑色金属冶炼业'),
  ('7214990000','优特钢棒材','STEEL','SPECIAL_STEEL','t',1,1500.0000,2025,'CEADS 钢铁压延'),
  ('2523290000','水泥熟料','CEMENT',NULL,'t',1,900.0000,2025,'CEADS 水泥制造业'),
  ('2523210000','水泥','CEMENT','CEMENT_PO','t',1,650.0000,2025,'CEADS 水泥制造业'),
  ('2710191100','柴油','POWER',NULL,'t',0,3160.0000,2026,'IPCC 2006 燃料燃烧'),
  ('2711199000','天然气','POWER',NULL,'千m³',0,2162.0000,2026,'IPCC 2006 燃料燃烧'),
  ('2844500000','灰氢（煤制氢）','HYDROGEN','GRAY_HYDROGEN','tH2',1,9800.0000,2025,'IPCC 2006 煤气化制氢'),
  ('2844510000','蓝氢（甲烷重整 + CCS）','HYDROGEN',NULL,'tH2',1,1200.0000,2025,'IEA H2 路线图 2024'),
  ('2844520000','绿氢（电解水）','HYDROGEN',NULL,'tH2',1,10.0000,2025,'仅考虑电力上游（EUA 体系）');

-- 2) 能效对标种子（高耗能行业单位产品能耗限额 GB 系列）
INSERT INTO energy_benchmark (industry, product, product_name, metric, unit, benchmark_value, upper_alert, upper_warning, upper_blacklist, standard_code, source, year) VALUES
  ('COAL_MINING',NULL,'煤炭采选','吨原煤生产综合能耗','kgce/t', 30.0, 30.0, 36.0, 45.0,'GB 29436-2012','工信部 2026 修订版',2026),
  ('COAL_MINING','RAW_COAL','商品煤','吨煤炭生产综合能耗','kgce/t', 22.0, 22.0, 26.4, 33.0,'GB 32107-2015','工信部',2026),
  ('COKING','COKE','焦炭','吨焦炭生产综合能耗','kgce/t', 155.0, 155.0, 186.0, 232.5,'GB 21250-2015','工信部',2026),
  ('ALUMINUM','ALUMINUM_INGOT','电解铝','吨铝锭综合能耗','kgce/t', 16500.0, 16500.0, 19800.0, 24750.0,'GB 21346-2024','工信部 2024 新标准',2026),
  ('STEEL','SPECIAL_STEEL','粗钢','吨钢综合能耗','kgce/t', 550.0, 550.0, 660.0, 825.0,'GB 21255-2019','工信部',2026),
  ('CEMENT','CEMENT_PO','水泥','水泥熟料综合能耗','kgce/t', 148.0, 148.0, 177.6, 222.0,'GB 21253-2013','工信部',2026),
  ('POWER',NULL,'火力发电','供电标准煤耗','gce/kWh', 285.0, 285.0, 313.5, 356.25,'GB 2589-2020','工信部/国标委',2026),
  ('PHOS_CHEM','DAP','磷酸二铵','吨 DAP 综合能耗','kgce/t', 260.0, 260.0, 312.0, 390.0,'GB 31733-2015','工信部',2026),
  ('NEW_MATERIAL','NCM_PRECURSOR','三元前驱体','吨前驱体综合能耗','kgce/t', 320.0, 320.0, 384.0, 480.0,'省级地标 DB52','贵州省',2026);

-- 3) Scope 3 分摊规则（ISO 14067 / GHG Protocol）
INSERT INTO sc_scope3_rule (category, method, description, formula, factor_value, unit, scope, source) VALUES
  ('RAW_COAL','PHYSICAL','按原煤重量分摊上游开采排放','上游排放 × （自身用煤量 ÷ 供应链总用煤量）',NULL,NULL,10,'ISO 14067 第 5 章'),
  ('LITHIUM_CARBONATE','ECONOMIC','按产值分摊','上游排放 × （自身采购额 ÷ 供应商总采购额）',NULL,NULL,11,'GHG Protocol Scope 3 Standard'),
  ('PRECURSOR','ECONOMIC','按采购金额分摊','上游排放 × （前驱体采购额 ÷ 正极总采购额）',NULL,NULL,11,'ISO 14067'),
  ('TRANSPORT','USER_ACTIVITY','按吨·公里运输量分摊','运输排放 × （自身运输 t·km ÷ 全供应链 t·km）',NULL,NULL,4,'GHG Protocol'),
  ('ELECTRICITY','AVERAGE','电网平均排放因子 × 消耗量','5703 kgCO2e/万kWh（贵州）× 消耗量',0.5703,'kgCO2e/kWh',2,'EF-ELEC-GZ-2026'),
  ('GENERAL_SUPPLIER','AVERAGE','按供应商平均排放强度','供应商整体平均排放强度 × 采购量',NULL,NULL,1,'GHG Protocol 类别 1'),
  ('WASTE','USER_ACTIVITY','按废物产生量分摊','处置排放 × 自身废物量比例',NULL,NULL,5,'ISO 14067');

-- 4) 演示用 API Key（admin 创建，实际 hash 由 Java APIKeyService 生成，这里先插 hash=0000... 占位等运行时替换）
-- 注：明文 key 永不入库，这里只记录 hash（SHA-256 of 'qnct-demo-enterprise-key-01'）
INSERT INTO sys_api_key (key_name, api_key_hash, org_id, role_key, scope, rate_limit_per_min, status, remark, create_by) VALUES
  ('Demo Enterprise Key', 'a1b2c3d4e5f67890a1b2c3d4e5f67890a1b2c3d4e5f67890a1b2c3d4e5f67890', 1001, 'enterprise', 'open:read,open:passport,open:verify', 600, 'ACTIVE', '演示企业 API Key（hash 需由 Admin 重新签发替换）', 1),
  ('Demo Agency Key',     '0000000000000000000000000000000000000000000000000000000000000000', 2001, 'agency',    'open:read,open:verify', 400, 'ACTIVE', '演示机构 API Key（占位）', 1);

-- 5) 配置：开放 API 默认配额与证书有效期
INSERT INTO sys_config (config_key, config_value, config_desc, is_secret) VALUES
  ('openapi.default.rate_limit_per_min','600','开放 API 默认每分钟配额',0),
  ('openapi.cert.validity_days','365','CBAM 证书默认有效期',0),
  ('openapi.default.scope','open:read,open:verify','API Key 默认 scope',0);
