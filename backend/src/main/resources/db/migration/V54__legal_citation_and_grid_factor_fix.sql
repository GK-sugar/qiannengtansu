-- ============================================================================
-- Flyway Migration: V54__legal_citation_and_grid_factor_fix
-- 目的: 修正政策文号、CBAM 2025/2083 遗漏、Scope 3 类别编号与贵州电网因子
--
-- 核对依据（2026-12）：
--   环气候〔2025〕23号（2025-03-20）全国碳市场扩围方案
--   环气候〔2024〕30号（2024-05-22）碳足迹管理体系实施方案（15 部门）
--   生态环境部、市场监管总局令第31号（2023-10-19；2026-09-20 修正）CCER 管理办法
--   发改环资〔2022〕622号（2022-04-22）碳排放统计核算体系实施方案
--   Regulation (EU) 2025/2083（OJ 2025-10-17，生效 2025-10-20）CBAM 简化修订
--   Implementing Regulation (EU) 2023/1773 生效 2023-09-16（过渡期 2023-10-01 起）
--   GHG Protocol Scope 3 Standard 类别 1-15
--   生态环境部、国家统计局 公告 2024 年第 33 号：2022 年贵州省级电力因子 0.4989 kgCO2/kWh
--   （全国电网 0.5366 不变，id=6001 不动）
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. 政策文号与日期修正
-- ----------------------------------------------------------------------------
UPDATE `policy_document`
SET `doc_no` = '环气候〔2025〕23号',
    `publish_date` = '2025-03-20',
    `effective_date` = '2025-03-20'
WHERE `doc_no` = '环办气候〔2025〕';

UPDATE `policy_document`
SET `doc_no` = '环气候〔2024〕30号',
    `publish_date` = '2024-05-22',
    `effective_date` = '2024-05-22'
WHERE `doc_no` = '环办气候〔2024〕15号';

UPDATE `policy_document`
SET `doc_no` = '生态环境部、市场监管总局令第31号',
    `summary` = '规范全国温室气体自愿减排项目与减排量交易活动，明确方法学、审定与登记规则；根据 2026-09-20《关于修改和废止部分规章的决定》修正。'
WHERE `doc_no` = '环办气候〔2023〕';

UPDATE `policy_document`
SET `doc_no` = '发改环资〔2022〕622号',
    `publish_date` = '2022-04-22',
    `effective_date` = '2022-04-22'
WHERE `doc_no` = '发改环资〔2022〕';

-- CBAM 过渡期实施条例：生效日 2023-09-16（10-01 为过渡期起点）
UPDATE `policy_document`
SET `effective_date` = '2023-09-16',
    `summary` = '细化 CBAM 过渡期（2023-10-01 至 2025-12-31）申报义务、隐含排放计算方法与默认值使用规则，与 2023/956 框架条例配套；自 2023-09-16 起生效。'
WHERE `doc_no` = 'Regulation (EU) 2023/1773';

-- 框架条例摘要补充正式期与简化修订关系
UPDATE `policy_document`
SET `summary` = '对进口钢铁、铝、水泥、化肥、电力、氢等产品征收碳边境成本；过渡期 2023-10-01 至 2025-12-31，2026-01-01 起进入正式期，经 (EU) 2025/2083 简化修订。'
WHERE `doc_no` = 'Regulation (EU) 2023/956';

-- 新增 CBAM 简化修订条例
INSERT INTO `policy_document` (`doc_no`,`title`,`issuer`,`publish_date`,`effective_date`,`category`,`summary`,`source_url`)
SELECT 'Regulation (EU) 2025/2083',
       '欧盟碳边境调节机制简化修订条例（CBAM Omnibus）',
       '欧盟议会与理事会',
       '2025-10-17',
       '2025-10-20',
       'CBAM',
       '修订 (EU) 2023/956：50 吨/年豁免仅适用钢铁、铝、化肥、水泥，不适用电力与氢；年度申报截止 9 月 30 日（首次 2027-09-30 覆盖 2026 年进口）；授权申报人须在 2026-03-31 前申请；自 2027 年起季度末证书持有比例不低于 50%。',
       'https://eur-lex.europa.eu/eli/reg/2025/2083/oj'
WHERE NOT EXISTS (SELECT 1 FROM `policy_document` WHERE `doc_no` = 'Regulation (EU) 2025/2083');

-- ----------------------------------------------------------------------------
-- 2. 合规日历：停用过渡期季度报告，更新正式期节点
-- ----------------------------------------------------------------------------
DELETE FROM `compliance_calendar` WHERE `title` = 'CBAM 过渡期季度报告';

UPDATE `compliance_calendar`
SET `deadline_md` = '09-30',
    `basis` = 'Regulation (EU) 2023/956（经 (EU) 2025/2083 修订）',
    `description` = '首次年度申报针对 2026 年进口，截止 2027-09-30；此后每年 9 月 30 日前申报上一年度并清缴证书；自 2027 年起季度末证书持有量不低于当年累计进口排放的 50%。'
WHERE `title` = 'CBAM 年度申报（正式期）';

INSERT INTO `compliance_calendar` (`title`,`period_type`,`deadline_md`,`applicable_to`,`basis`,`description`,`source_type`)
SELECT 'CBAM 授权申报人资格申请',
       'ANNUAL',
       '2026-03-31',
       '对欧进口 CBAM 货物的欧盟进口商/间接海关代表',
       'Regulation (EU) 2023/956 第 5 条（经 (EU) 2025/2083 修订）',
       '一次性节点：2026-03-31 前向成员国主管机关申请授权申报人资格；仅年度进口 ≤50 吨且非电力/氢的进口商可豁免。',
       'POLICY'
WHERE NOT EXISTS (SELECT 1 FROM `compliance_calendar` WHERE `title` = 'CBAM 授权申报人资格申请');

-- ----------------------------------------------------------------------------
-- 3. Scope 3 类别与出处（GHG Protocol Scope 3 Standard）
-- ----------------------------------------------------------------------------
UPDATE `sc_scope3_rule`
SET `scope` = 1, `source` = 'GHG Protocol Scope 3 Standard 类别1（采购商品和服务）'
WHERE `category` = 'RAW_COAL' AND `method` = 'PHYSICAL';

UPDATE `sc_scope3_rule`
SET `scope` = 1, `source` = 'GHG Protocol Scope 3 Standard 类别1（采购商品和服务）'
WHERE `category` = 'LITHIUM_CARBONATE' AND `method` = 'ECONOMIC';

UPDATE `sc_scope3_rule`
SET `scope` = 1, `source` = 'GHG Protocol Scope 3 Standard 类别1（采购商品和服务）'
WHERE `category` = 'PRECURSOR' AND `method` = 'ECONOMIC';

UPDATE `sc_scope3_rule`
SET `scope` = 4, `source` = 'GHG Protocol Scope 3 Standard 类别4（上游运输和配送）'
WHERE `category` = 'TRANSPORT' AND `method` = 'USER_ACTIVITY';

UPDATE `sc_scope3_rule`
SET `scope` = 3,
    `factor_value` = 0.4989,
    `description` = '外购电力（Scope 2 排放；按 GHG Protocol Scope 3 类别3 口径列示）',
    `formula` = '0.4989 kgCO2e/kWh（贵州电网 2022 年因子）× 消耗量',
    `source` = 'GHG Protocol Scope 3 Standard 类别3（燃料和能源相关活动）；电力因子：生态环境部、国家统计局公告2024年第33号'
WHERE `category` = 'ELECTRICITY' AND `method` = 'AVERAGE';

UPDATE `sc_scope3_rule`
SET `scope` = 1, `source` = 'GHG Protocol Scope 3 Standard 类别1（采购商品和服务）'
WHERE `category` = 'GENERAL_SUPPLIER' AND `method` = 'AVERAGE';

UPDATE `sc_scope3_rule`
SET `scope` = 5, `source` = 'GHG Protocol Scope 3 Standard 类别5（运营中产生的废弃物）'
WHERE `category` = 'WASTE' AND `method` = 'USER_ACTIVITY';

ALTER TABLE `sc_scope3_rule`
  MODIFY COLUMN `scope` TINYINT DEFAULT 3 COMMENT 'GHG Protocol Scope 3 类别 1-15';

-- ----------------------------------------------------------------------------
-- 4. 贵州电网因子：0.5703 是全国碳市场履约口径，不是贵州省级因子
-- ----------------------------------------------------------------------------
UPDATE `emission_factor`
SET `factor_code` = 'EF-ELEC-GZ-2022',
    `factor_name` = '贵州省电网平均二氧化碳排放因子（2022年）',
    `factor_value` = 4989.000000,
    `factor_year` = 2022,
    `version` = 'V2.0',
    `source_org` = '生态环境部、国家统计局公告2024年第33号'
WHERE `id` = 6019;
