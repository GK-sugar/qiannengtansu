-- ============================================================================
-- 标准与政策库：方法学（GB/T 32150/32151 等）/ 政策文件 / 合规日历
-- 数据来源：国家标准全文公开系统、生态环境部、欧盟官方公报、平台规则
-- ============================================================================

CREATE TABLE IF NOT EXISTS `methodology_library` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `code`           VARCHAR(64) NOT NULL COMMENT '标准编号',
  `title`          VARCHAR(255) NOT NULL COMMENT '标准名称',
  `category`       VARCHAR(32) NOT NULL COMMENT '类别: GENERAL通则/INDUSTRY行业/FOOTPRINT产品足迹',
  `industry`       VARCHAR(64) DEFAULT NULL COMMENT '适用行业',
  `publish_date`   DATE DEFAULT NULL COMMENT '发布日期',
  `effective_date` DATE DEFAULT NULL COMMENT '实施日期',
  `summary`        VARCHAR(500) DEFAULT NULL COMMENT '适用范围摘要',
  `source`         VARCHAR(128) DEFAULT NULL COMMENT '发布机构',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_method_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='温室气体核算方法学标准库';

CREATE TABLE IF NOT EXISTS `policy_document` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `doc_no`         VARCHAR(128) NOT NULL COMMENT '文号/法规编号',
  `title`          VARCHAR(255) NOT NULL,
  `issuer`         VARCHAR(128) NOT NULL COMMENT '发布机构',
  `publish_date`   DATE DEFAULT NULL,
  `effective_date` DATE DEFAULT NULL,
  `category`       VARCHAR(32) NOT NULL COMMENT 'MARKET碳市场/CBAM/CARBON_FOOTPRINT/MRV 等',
  `summary`        VARCHAR(800) DEFAULT NULL,
  `source_url`     VARCHAR(255) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_policy_no` (`doc_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='碳管理政策法规库';

CREATE TABLE IF NOT EXISTS `compliance_calendar` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `title`          VARCHAR(255) NOT NULL,
  `period_type`    VARCHAR(16) NOT NULL COMMENT 'MONTHLY/QUARTERLY/ANNUAL',
  `deadline_md`    VARCHAR(16) NOT NULL COMMENT '截止日 MM-dd（年度类可填具体日期）',
  `applicable_to`  VARCHAR(128) NOT NULL COMMENT '适用主体',
  `basis`          VARCHAR(255) NOT NULL COMMENT '依据文件/平台规则',
  `description`    VARCHAR(500) DEFAULT NULL,
  `source_type`    VARCHAR(16) NOT NULL DEFAULT 'POLICY' COMMENT 'POLICY政策要求/PLATFORM平台规则',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='合规日历（申报与履约节点）';

INSERT INTO `methodology_library` (`code`,`title`,`category`,`industry`,`publish_date`,`effective_date`,`summary`,`source`) VALUES
('GB/T 32150-2015','工业企业温室气体排放核算和报告通则','GENERAL',NULL,'2015-11-19','2016-06-01','规定工业企业温室气体排放核算边界、核算方法、数据质量与报告要求，是行业核算标准的通则。','国家标准化管理委员会'),
('GB/T 32151.1-2015','温室气体排放核算与报告要求 第1部分：发电企业','INDUSTRY','电力','2015-11-19','2016-06-01','适用于发电企业化石燃料燃烧排放、脱硫过程排放及净购入电力热力排放的核算与报告。','国家标准化管理委员会'),
('GB/T 32151.2-2015','温室气体排放核算与报告要求 第2部分：电网企业','INDUSTRY','电力','2015-11-19','2016-06-01','适用于电网企业输配电环节六氟化硫逸散与净购入电力排放核算。','国家标准化管理委员会'),
('GB/T 32151.3-2015','温室气体排放核算与报告要求 第3部分：镁冶炼企业','INDUSTRY','有色金属','2015-11-19','2016-06-01','适用于镁冶炼企业燃料燃烧、过程排放与净购入电力热力排放核算。','国家标准化管理委员会'),
('GB/T 32151.4-2015','温室气体排放核算与报告要求 第4部分：铝冶炼企业','INDUSTRY','有色金属','2015-11-19','2016-06-01','适用于电解铝与铝加工企业阳极效应、燃料燃烧及电力热力排放核算。','国家标准化管理委员会'),
('GB/T 32151.5-2015','温室气体排放核算与报告要求 第5部分：钢铁生产企业','INDUSTRY','钢铁','2015-11-19','2016-06-01','适用于钢铁生产企业化石燃料燃烧、工业过程及净购入电力热力排放核算。','国家标准化管理委员会'),
('GB/T 32151.6-2015','温室气体排放核算与报告要求 第6部分：民用航空企业','INDUSTRY','航空','2015-11-19','2016-06-01','适用于民用航空企业航空器燃料燃烧排放核算。','国家标准化管理委员会'),
('GB/T 32151.7-2015','温室气体排放核算与报告要求 第7部分：石油天然气生产企业','INDUSTRY','油气','2015-11-19','2016-06-01','适用于油气勘探开采、集输与处理环节的燃烧、逸散与火炬排放核算。','国家标准化管理委员会'),
('GB/T 32151.8-2015','温室气体排放核算与报告要求 第8部分：化工生产企业','INDUSTRY','化工','2015-11-19','2016-06-01','适用于化工生产企业燃料燃烧、过程排放与净购入电力热力排放核算。','国家标准化管理委员会'),
('GB/T 32151.9-2015','温室气体排放核算与报告要求 第9部分：水泥生产企业','INDUSTRY','建材','2015-11-19','2016-06-01','适用于水泥生产企业碳酸盐分解过程排放、燃料燃烧与电力热力排放核算。','国家标准化管理委员会'),
('GB/T 32151.10-2015','温室气体排放核算与报告要求 第10部分：陶瓷生产企业','INDUSTRY','建材','2015-11-19','2016-06-01','适用于陶瓷生产企业燃料燃烧、过程排放与净购入电力热力排放核算。','国家标准化管理委员会'),
('GB/T 24067-2024','温室气体 产品碳足迹 量化要求和指南','FOOTPRINT',NULL,'2024-08-23','2025-03-01','规定产品碳足迹量化原则、生命周期边界、数据质量与报告要求，替代旧版 ISO 14067 转化标准。','国家标准化管理委员会');

INSERT INTO `policy_document` (`doc_no`,`title`,`issuer`,`publish_date`,`effective_date`,`category`,`summary`,`source_url`) VALUES
('国务院令第775号','碳排放权交易管理暂行条例','国务院','2024-01-25','2024-05-01','MARKET','全国碳排放权交易市场首部行政法规，明确重点排放单位义务、配额清缴与法律责任。','https://www.gov.cn/zhengce/content/202401/content_6928770.htm'),
('环办气候函〔2024〕','企业温室气体排放核算与报告指南 发电设施（2024版）','生态环境部','2024-03-15','2024-03-15','MRV','规范发电行业重点排放单位温室气体排放核算方法、数据质量控制与月度存证要求。','https://www.mee.gov.cn/'),
('环办气候〔2023〕','温室气体自愿减排交易管理办法（试行）','生态环境部、市场监管总局','2023-10-19','2023-10-19','MARKET','规范全国温室气体自愿减排项目与减排量交易活动，明确方法学、审定与登记规则。','https://www.mee.gov.cn/'),
('Regulation (EU) 2023/956','欧盟碳边境调节机制（CBAM）条例','欧盟议会与理事会','2023-05-17','2023-10-01','CBAM','对进口钢铁、铝、水泥、化肥、电力、氢等产品征收碳边境成本，2023-10 起过渡期申报。','https://eur-lex.europa.eu/eli/reg/2023/956/oj'),
('环办气候〔2024〕15号','关于建立碳足迹管理体系的实施方案','生态环境部等15部门','2024-05-29','2024-05-29','CARBON_FOOTPRINT','部署产品碳足迹核算标准、因子数据库、标识认证与国际互认工作。','https://www.mee.gov.cn/'),
('环办气候〔2025〕','全国碳排放权交易市场覆盖钢铁、水泥、铝冶炼行业工作方案','生态环境部','2025-03-26','2025-03-26','MARKET','将钢铁、水泥、铝冶炼行业纳入全国碳市场，明确纳入时间与配额分配安排。','https://www.mee.gov.cn/'),
('发改环资〔2022〕','关于加快建立统一规范的碳排放统计核算体系实施方案','国家发展改革委等','2022-08-19','2022-08-19','MRV','建立全国及地方碳排放统计核算制度、行业核算方法与数据质量管理机制。','https://www.ndrc.gov.cn/');

INSERT INTO `compliance_calendar` (`title`,`period_type`,`deadline_md`,`applicable_to`,`basis`,`description`,`source_type`) VALUES
('全国碳市场年度排放报告提交','ANNUAL','03-31','发电、钢铁、水泥、铝冶炼等重点排放单位','《碳排放权交易管理暂行条例》及年度工作通知','提交上一年度温室气体排放报告及支撑材料。','POLICY'),
('年度排放报告核查完成','ANNUAL','06-30','重点排放单位与核查机构','生态环境部年度碳市场工作通知','完成上一年度排放报告核查并出具核查结论。','POLICY'),
('CBAM 过渡期季度报告','QUARTERLY','季度结束后 1 个月内','对欧出口钢铁/铝/水泥/化肥/电力/氢的企业','Regulation (EU) 2023/956 过渡期实施条例','提交进口产品隐含排放季度报告。','POLICY'),
('配额清缴履约','ANNUAL','12-31','纳入全国碳市场的重点排放单位','《碳排放权交易管理暂行条例》','按年度配额完成清缴履约。','POLICY'),
('月度碳排放数据存证','MONTHLY','次月 15 日','重点排放单位','平台数据质量管理规则','完成当月活动数据与凭证上传，进入月度存证。','PLATFORM'),
('产品碳足迹护照年度更新','ANNUAL','04-30','已签发碳足迹护照的企业','平台护照管理规则','更新产品碳足迹核算结果并申请年度复核。','PLATFORM');
