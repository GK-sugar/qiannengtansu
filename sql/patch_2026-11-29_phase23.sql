-- ============================================================================
-- 黔能碳溯 · Phase 2/3 功能补齐补丁（2026-11-29）
-- 覆盖《功能差距清单》剩余缺口：
--   G2.1 煤矿瓦斯逃逸 + G2.2 GB 21522—2024 合规校验
--   G3.1/G3.4 CBAM 正式期申报 + 安装设施注册
--   G6.1 企业碳账户 + 全国碳市场履约（配额/CCER）
--   G7.1 产品碳足迹（ISO 14067）+ G7.3 EPD 声明
--   G8.1 核查工作台（抽样/发现/CAP/核查声明）
-- 幂等：可重复执行
-- ============================================================================

-- ---------- G2. 煤矿瓦斯抽采/利用/销毁台账 ----------
CREATE TABLE IF NOT EXISTS `ent_vam_record` (
  `id`                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `org_id`              BIGINT UNSIGNED NOT NULL COMMENT '企业id',
  `period`              VARCHAR(16) NOT NULL COMMENT '核算期 YYYY-MM',
  `mine_name`           VARCHAR(128) DEFAULT NULL COMMENT '矿井名称',
  `mine_type`           VARCHAR(16) NOT NULL DEFAULT 'EXISTING' COMMENT 'NEW新建/EXISTING现有',
  `drainage_volume`     DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '瓦斯抽采量(万m³)',
  `ch4_conc`            DECIMAL(6,2) NOT NULL DEFAULT 0 COMMENT '甲烷浓度(%)',
  `pure_flow`           DECIMAL(12,4) NOT NULL DEFAULT 0 COMMENT '抽采纯量(m³/min)',
  `utilization_volume`  DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '利用量(万m³)',
  `destroyed_volume`    DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '销毁量(万m³)',
  `vam_volume`          DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '通风瓦斯VAM量(万m³)',
  `vam_conc`            DECIMAL(6,2) NOT NULL DEFAULT 0.75 COMMENT 'VAM 甲烷浓度(%)',
  `gwp_ch4`             DECIMAL(6,2) NOT NULL DEFAULT 28 COMMENT '甲烷 GWP（AR5=28）',
  `emission_co2e`       DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '逃逸排放(tCO2e)',
  `compliance_status`   VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'COMPLIANT合规/WARNING预警/VIOLATION违规/PENDING待核',
  `violation_note`      VARCHAR(255) DEFAULT NULL COMMENT '违规说明',
  `create_time`         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted`             TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_vam_org_period` (`org_id`,`period`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='煤矿瓦斯抽采利用台账（GB 21522）';

-- 兼容旧版 phase23：旧库表已存在但缺新列，幂等补列
SET @ddl = (SELECT IF(COUNT(*)=0,
  'ALTER TABLE `ent_vam_record` ADD COLUMN `mine_type` VARCHAR(16) NOT NULL DEFAULT ''EXISTING''',
  'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema=DATABASE() AND table_name='ent_vam_record' AND column_name='mine_type');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*)=0,
  'ALTER TABLE `ent_vam_record` ADD COLUMN `vam_conc` DECIMAL(6,2) NOT NULL DEFAULT 0.75',
  'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema=DATABASE() AND table_name='ent_vam_record' AND column_name='vam_conc');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*)=0,
  'ALTER TABLE `ent_vam_record` ADD COLUMN `gwp_ch4` DECIMAL(6,2) NOT NULL DEFAULT 28',
  'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema=DATABASE() AND table_name='ent_vam_record' AND column_name='gwp_ch4');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- G3.4 CBAM 安装设施注册 ----------
CREATE TABLE IF NOT EXISTS `ent_cbam_installation` (
  `id`                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `org_id`            BIGINT UNSIGNED NOT NULL COMMENT '企业id',
  `installation_code` VARCHAR(64) NOT NULL COMMENT 'CBAM 安装设施编号',
  `name`              VARCHAR(128) NOT NULL COMMENT '设施名称',
  `cn_code`           VARCHAR(32) DEFAULT NULL COMMENT 'CN 编码',
  `country_region`    VARCHAR(64) DEFAULT NULL COMMENT '所在国家/地区',
  `latitude`          DECIMAL(10,6) DEFAULT NULL COMMENT '纬度',
  `longitude`         DECIMAL(10,6) DEFAULT NULL COMMENT '经度',
  `capacity`          DECIMAL(18,4) DEFAULT NULL COMMENT '年产能(t/a)',
  `process_route`     VARCHAR(128) DEFAULT NULL COMMENT '工艺路线',
  `parent_company`    VARCHAR(128) DEFAULT NULL COMMENT '母公司',
  `verifier`          VARCHAR(128) DEFAULT NULL COMMENT '认可核查机构',
  `status`            VARCHAR(16) NOT NULL DEFAULT 'REGISTERED' COMMENT 'REGISTERED/VERIFIED/DISABLED',
  `create_time`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted`           TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_cbam_inst_code` (`installation_code`),
  KEY `idx_cbam_inst_org` (`org_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='CBAM 安装设施注册表';

-- ---------- G3.1 CBAM 年度申报 ----------
CREATE TABLE IF NOT EXISTS `ent_cbam_declaration` (
  `id`                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `org_id`              BIGINT UNSIGNED NOT NULL,
  `installation_id`     BIGINT UNSIGNED DEFAULT NULL,
  `period_year`         INT NOT NULL COMMENT '申报年度',
  `cn_code`             VARCHAR(32) DEFAULT NULL,
  `product_name`        VARCHAR(128) DEFAULT NULL,
  `export_qty`          DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '出口量(t)，50t 以下豁免',
  `direct_emission`     DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '直接排放(tCO2e)',
  `indirect_emission`   DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '间接排放(tCO2e)',
  `embedded_emission`   DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '隐含排放合计(tCO2e)',
  `free_allowance_pct`  DECIMAL(6,2) NOT NULL DEFAULT 97.5 COMMENT '免费配额比例(%)',
  `eua_price`           DECIMAL(12,4) NOT NULL DEFAULT 87.27 COMMENT 'EUA 参考价(EUR/t)',
  `certificate_cost`    DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '应购证书成本(EUR)',
  `exempt`              TINYINT NOT NULL DEFAULT 0 COMMENT '1=50t 豁免',
  `status`              VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/SUBMITTED/ACCEPTED',
  `create_time`         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted`             TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_cbam_decl_org` (`org_id`,`period_year`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='CBAM 年度申报表';

-- ---------- G6.1 企业碳账户 ----------
CREATE TABLE IF NOT EXISTS `ent_carbon_account` (
  `id`                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `org_id`            BIGINT UNSIGNED NOT NULL,
  `period_year`       INT NOT NULL,
  `quota`             DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '年度配额(tCO2e)',
  `actual_emission`   DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '实际排放(tCO2e)',
  `ccer_offset`       DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT 'CCER 抵消量(tCO2e)',
  `balance`           DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '结余=配额+CCER-实际',
  `compliance_status` VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'SURPLUS盈余/DEFICIT缺口/BALANCED平衡/PENDING',
  `create_time`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted`           TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_carbon_acct` (`org_id`,`period_year`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='企业碳账户与履约表';

-- ---------- G7.1 产品碳足迹 / G7.3 EPD ----------
CREATE TABLE IF NOT EXISTS `ent_product_footprint` (
  `id`               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `org_id`           BIGINT UNSIGNED NOT NULL,
  `product_name`     VARCHAR(128) NOT NULL,
  `functional_unit`  VARCHAR(64) NOT NULL DEFAULT '1 t' COMMENT '功能单位',
  `period`           VARCHAR(16) NOT NULL,
  `output_qty`       DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '产量',
  `total_co2e`       DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '总排放(tCO2e)',
  `per_unit`         DECIMAL(18,6) NOT NULL DEFAULT 0 COMMENT '单位产品碳足迹',
  `standard`         VARCHAR(32) NOT NULL DEFAULT 'ISO14067',
  `boundary`         VARCHAR(128) DEFAULT NULL,
  `epd_no`           VARCHAR(64) DEFAULT NULL COMMENT 'EPD 声明编号',
  `epd_status`       VARCHAR(16) NOT NULL DEFAULT 'NONE' COMMENT 'NONE/DECLARED/VERIFIED',
  `create_time`      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted`          TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_fp_org` (`org_id`,`period`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='产品碳足迹与 EPD 声明';

-- ---------- G8.1 核查工作台发现项 ----------
CREATE TABLE IF NOT EXISTS `gov_verification_finding` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `task_id`     BIGINT UNSIGNED DEFAULT NULL COMMENT '关联核查任务id',
  `task_no`     VARCHAR(64) DEFAULT NULL COMMENT '核查任务编号',
  `ent_name`    VARCHAR(128) DEFAULT NULL COMMENT '被核查企业',
  `category`    VARCHAR(16) NOT NULL DEFAULT 'FINDING' COMMENT 'SAMPLING抽样/FINDING发现/CAP整改/STATEMENT声明',
  `content`     VARCHAR(500) NOT NULL COMMENT '内容',
  `risk`        VARCHAR(8) NOT NULL DEFAULT '中' COMMENT '高/中/低',
  `owner`       VARCHAR(64) DEFAULT NULL COMMENT '责任人',
  `deadline`    DATE DEFAULT NULL COMMENT '整改期限',
  `status`      VARCHAR(16) NOT NULL DEFAULT 'OPEN' COMMENT 'OPEN/CLOSED',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted`     TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_finding_task` (`task_id`),
  KEY `idx_finding_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='核查工作台发现/整改/声明';

SELECT 'phase23 schema applied' AS result;
