-- ============================================================================
-- 黔能碳溯（QNCT）· MySQL 8.0 核心表结构设计（DDL）
-- 贵州省重点产业碳足迹双轨合规与多级溯源智能系统
-- ----------------------------------------------------------------------------
-- 规范说明：
--   1) 字符集 utf8mb4 / 排序规则 utf8mb4_unicode_ci，兼容中文与 emoji。
--   2) 通用字段：id 主键、create_time、update_time、create_by(操作人id)、
--      update_by、deleted(逻辑删除 0/1)。
--   3) 金额/排放量统一 DECIMAL，避免浮点误差；状态用 VARCHAR 便于可读与扩展。
--   4) 为“两周极速交付”，表间采用逻辑外键 + 索引（不建硬外键约束），
--      由应用层维护一致性；业务编号统一冗余 biz_no 以便检索。
--   5) 所有平台字典值在 sys_dict_item 维护，避免散落的常量。
-- ============================================================================

CREATE DATABASE IF NOT EXISTS `qnct`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE `qnct`;

-- ============================================================================
-- 一、平台域：组织 / 用户 / RBAC / 字典 / 配置 / 通知
-- ============================================================================

-- 1. 组织/机构表（企业、省厅及下辖部门、核查机构、平台自身）
DROP TABLE IF EXISTS `sys_org`;
CREATE TABLE `sys_org` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `org_type`       VARCHAR(20)  NOT NULL COMMENT '机构类型: PLATFORM平台/GOV省厅/AGENCY核查机构/ENTERPRISE企业',
  `name`           VARCHAR(128) NOT NULL COMMENT '机构全称',
  `short_name`     VARCHAR(64)  DEFAULT NULL COMMENT '简称',
  `org_code`       VARCHAR(64)  DEFAULT NULL COMMENT '统一社会信用代码',
  `parent_id`      BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '上级机构id(省厅下设市/州子节点)',
  `province`       VARCHAR(32)  DEFAULT NULL COMMENT '省',
  `city`           VARCHAR(32)  DEFAULT NULL COMMENT '市/州',
  `district`       VARCHAR(32)  DEFAULT NULL COMMENT '区/县',
  `address`        VARCHAR(255) DEFAULT NULL COMMENT '详细地址',
  `industry_code`  VARCHAR(32)  DEFAULT NULL COMMENT '国民经济行业代码',
  `industry_type`  VARCHAR(64)  DEFAULT NULL COMMENT '行业分类: 煤炭开采/新能源材料/其他',
  `legal_person`   VARCHAR(64)  DEFAULT NULL COMMENT '法定代表人',
  `contact_name`   VARCHAR(64)  DEFAULT NULL COMMENT '联系人',
  `contact_phone`  VARCHAR(32)  DEFAULT NULL COMMENT '联系电话',
  `credit_rating`  VARCHAR(8)   DEFAULT NULL COMMENT '信用等级',
  `logo_url`       VARCHAR(255) DEFAULT NULL COMMENT 'Logo地址',
  `license_url`    VARCHAR(255) DEFAULT NULL COMMENT '营业执照/资质文件地址',
  `status`         VARCHAR(16)  NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED启用/DISABLED停用/PENDING待审核',
  `create_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by`      BIGINT UNSIGNED DEFAULT NULL COMMENT '创建人id',
  `update_by`      BIGINT UNSIGNED DEFAULT NULL COMMENT '更新人id',
  `deleted`        TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0否/1是',
  PRIMARY KEY (`id`),
  KEY `idx_org_type` (`org_type`),
  KEY `idx_org_code` (`org_code`),
  KEY `idx_org_parent` (`parent_id`),
  KEY `idx_org_region` (`province`,`city`,`district`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='组织/机构表';

-- 2. 用户表
DROP TABLE IF EXISTS `sys_user`;
CREATE TABLE `sys_user` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `org_id`          BIGINT UNSIGNED NOT NULL COMMENT '所属机构id',
  `username`        VARCHAR(64)  NOT NULL COMMENT '登录账号',
  `password`        VARCHAR(255) NOT NULL COMMENT '密码哈希(BCrypt)',
  `real_name`       VARCHAR(64)  DEFAULT NULL COMMENT '真实姓名',
  `phone`           VARCHAR(32)  DEFAULT NULL COMMENT '手机号',
  `email`           VARCHAR(128) DEFAULT NULL COMMENT '邮箱',
  `avatar`          VARCHAR(255) DEFAULT NULL COMMENT '头像地址',
  `user_type`       VARCHAR(20)  NOT NULL COMMENT '用户类型: ADMIN超管/GOV监管/AGENCY核查/ENTERPRISE企业',
  `position`        VARCHAR(64)  DEFAULT NULL COMMENT '岗位/职务',
  `status`          VARCHAR(16)  NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED/DISABLED/LOCKED',
  `last_login_time` DATETIME DEFAULT NULL COMMENT '最后登录时间',
  `last_login_ip`   VARCHAR(64)  DEFAULT NULL COMMENT '最后登录IP',
  `create_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by`       BIGINT UNSIGNED DEFAULT NULL COMMENT '创建人id',
  `update_by`       BIGINT UNSIGNED DEFAULT NULL COMMENT '更新人id',
  `deleted`         TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_username` (`username`),
  KEY `idx_user_org` (`org_id`),
  KEY `idx_user_phone` (`phone`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户表';

-- 3. 角色表
DROP TABLE IF EXISTS `sys_role`;
CREATE TABLE `sys_role` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `role_code`   VARCHAR(64)  NOT NULL COMMENT '角色编码: SUPER_ADMIN/GOV_ADMIN/GOV_REVIEWER/GOV_INSPECTOR/AGENCY_REVIEWER/ENT_ADMIN/ENT_USER...',
  `role_name`   VARCHAR(64)  NOT NULL COMMENT '角色名称',
  `role_type`   VARCHAR(20)  NOT NULL COMMENT '角色归属: ADMIN/GOV/AGENCY/ENTERPRISE',
  `data_scope`  VARCHAR(20)  NOT NULL DEFAULT 'SELF_ORG' COMMENT '数据范围: ALL全部/REGION辖区/ORG本机构/SELF本人',
  `remark`      VARCHAR(255) DEFAULT NULL COMMENT '备注',
  `status`      VARCHAR(16)  NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED/DISABLED',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`     TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_code` (`role_code`),
  KEY `idx_role_type` (`role_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='角色表';

-- 4. 权限/菜单表
DROP TABLE IF EXISTS `sys_permission`;
CREATE TABLE `sys_permission` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `parent_id`   BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '父级id(树形菜单)',
  `perm_type`   VARCHAR(16)  NOT NULL DEFAULT 'MENU' COMMENT '类型: MENU菜单/BUTTON按钮/API接口',
  `perm_code`   VARCHAR(128) NOT NULL COMMENT '权限标识, 如 ent:report:export',
  `perm_name`   VARCHAR(64)  NOT NULL COMMENT '权限名称',
  `route_path`  VARCHAR(255) DEFAULT NULL COMMENT '前端路由路径',
  `component`   VARCHAR(255) DEFAULT NULL COMMENT '前端组件路径',
  `icon`        VARCHAR(64)  DEFAULT NULL COMMENT '图标',
  `sort`        INT NOT NULL DEFAULT 0 COMMENT '排序',
  `visible`     TINYINT NOT NULL DEFAULT 1 COMMENT '是否可见: 0否/1是',
  `status`      VARCHAR(16)  NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED/DISABLED',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`     TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_perm_code` (`perm_code`),
  KEY `idx_perm_parent` (`parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='权限/菜单表';

-- 5. 用户-角色关联表
DROP TABLE IF EXISTS `sys_user_role`;
CREATE TABLE `sys_user_role` (
  `id`      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '用户id',
  `role_id` BIGINT UNSIGNED NOT NULL COMMENT '角色id',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_role` (`user_id`,`role_id`),
  KEY `idx_ur_role` (`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户-角色关联表';

-- 6. 角色-权限关联表
DROP TABLE IF EXISTS `sys_role_permission`;
CREATE TABLE `sys_role_permission` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `role_id`       BIGINT UNSIGNED NOT NULL COMMENT '角色id',
  `permission_id` BIGINT UNSIGNED NOT NULL COMMENT '权限id',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_perm` (`role_id`,`permission_id`),
  KEY `idx_rp_perm` (`permission_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='角色-权限关联表';

-- 7. 数据字典类型
DROP TABLE IF EXISTS `sys_dict_type`;
CREATE TABLE `sys_dict_type` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `dict_code`   VARCHAR(64) NOT NULL COMMENT '字典编码, 如 INDUSTRY_TYPE',
  `dict_name`   VARCHAR(64) NOT NULL COMMENT '字典名称',
  `remark`      VARCHAR(255) DEFAULT NULL COMMENT '备注',
  `status`      VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED/DISABLED',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dict_code` (`dict_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='数据字典类型表';

-- 8. 数据字典项
DROP TABLE IF EXISTS `sys_dict_item`;
CREATE TABLE `sys_dict_item` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `dict_code`   VARCHAR(64) NOT NULL COMMENT '所属字典编码',
  `item_label`  VARCHAR(64) NOT NULL COMMENT '显示名称',
  `item_value`  VARCHAR(64) NOT NULL COMMENT '存储值',
  `sort`        INT NOT NULL DEFAULT 0 COMMENT '排序',
  `enabled`     TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用: 0否/1是',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_dict_item_code` (`dict_code`),
  KEY `idx_dict_item_enabled` (`dict_code`,`enabled`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='数据字典项表';

-- 9. 系统配置表
DROP TABLE IF EXISTS `sys_config`;
CREATE TABLE `sys_config` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `config_key`  VARCHAR(128) NOT NULL COMMENT '配置键',
  `config_value` TEXT DEFAULT NULL COMMENT '配置值',
  `config_desc` VARCHAR(255) DEFAULT NULL COMMENT '配置说明',
  `is_secret`   TINYINT NOT NULL DEFAULT 0 COMMENT '是否敏感: 0否/1是(加密存储)',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_config_key` (`config_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统配置表';

-- 10. 站内通知表
DROP TABLE IF EXISTS `sys_notification`;
CREATE TABLE `sys_notification` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '接收用户id',
  `biz_type`    VARCHAR(64) DEFAULT NULL COMMENT '业务类型: REVIEW/INSPECTION/PASSPORT/PACKAGE...',
  `title`       VARCHAR(128) NOT NULL COMMENT '标题',
  `content`     TEXT DEFAULT NULL COMMENT '内容',
  `read_flag`   TINYINT NOT NULL DEFAULT 0 COMMENT '是否已读: 0否/1是',
  `read_time`   DATETIME DEFAULT NULL COMMENT '阅读时间',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_notify_user` (`user_id`,`read_flag`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站内通知表';

-- ============================================================================
-- 二、平台域：文件 / 审计 / 哈希链存证 / 监控指标
-- ============================================================================

-- 11. 文件表（统一管理 OSS/本地文件）
DROP TABLE IF EXISTS `sys_file`;
CREATE TABLE `sys_file` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `org_id`       BIGINT UNSIGNED DEFAULT NULL COMMENT '所属机构id',
  `user_id`      BIGINT UNSIGNED DEFAULT NULL COMMENT '上传人id',
  `file_name`    VARCHAR(255) NOT NULL COMMENT '原始文件名',
  `file_path`    VARCHAR(500) NOT NULL COMMENT '存储路径/OSS Key',
  `file_type`    VARCHAR(64)  DEFAULT NULL COMMENT '文件类型: IMAGE/PDF/DOCX/ZIP/XLSX',
  `file_size`    BIGINT UNSIGNED DEFAULT 0 COMMENT '文件大小(字节)',
  `md5`          CHAR(32)     DEFAULT NULL COMMENT 'MD5摘要',
  `storage_type` VARCHAR(16)  NOT NULL DEFAULT 'LOCAL' COMMENT 'LOCAL本地/OSS',
  `bucket`       VARCHAR(128) DEFAULT NULL COMMENT 'OSS Bucket',
  `biz_type`     VARCHAR(32)  DEFAULT NULL COMMENT '业务来源: LAB_REPORT/CHECKIN_PHOTO/REPORT_FILE/PACKAGE...',
  `biz_id`       BIGINT UNSIGNED DEFAULT NULL COMMENT '关联业务id',
  `create_time`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `deleted`      TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_file_biz` (`biz_type`,`biz_id`),
  KEY `idx_file_md5` (`md5`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='文件表';

-- 12. 全量审计日志表
DROP TABLE IF EXISTS `sys_audit_log`;
CREATE TABLE `sys_audit_log` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`         BIGINT UNSIGNED DEFAULT NULL COMMENT '操作人id',
  `username`        VARCHAR(64) DEFAULT NULL COMMENT '操作人账号(冗余)',
  `real_name`       VARCHAR(64) DEFAULT NULL COMMENT '操作人姓名(冗余)',
  `org_id`          BIGINT UNSIGNED DEFAULT NULL COMMENT '机构id',
  `module`          VARCHAR(64) DEFAULT NULL COMMENT '模块: AUTH/CARBON/PACKAGE/PASSPORT/RBAC...',
  `action`          VARCHAR(64) DEFAULT NULL COMMENT '操作: LOGIN/EXPORT/REVIEW/ISSUE/DELETE...',
  `resource_type`   VARCHAR(64) DEFAULT NULL COMMENT '资源类型',
  `resource_id`     BIGINT UNSIGNED DEFAULT NULL COMMENT '资源id',
  `method`          VARCHAR(16) DEFAULT NULL COMMENT 'HTTP方法',
  `url`             VARCHAR(255) DEFAULT NULL COMMENT '请求URL',
  `ip`              VARCHAR(64) DEFAULT NULL COMMENT '来源IP',
  `user_agent`      VARCHAR(255) DEFAULT NULL COMMENT 'User-Agent',
  `request_params`  TEXT DEFAULT NULL COMMENT '请求参数(脱敏)',
  `response_status` INT DEFAULT NULL COMMENT '响应状态码',
  `result`          VARCHAR(16) DEFAULT NULL COMMENT 'SUCCESS/FAIL',
  `duration_ms`     INT DEFAULT NULL COMMENT '耗时(毫秒)',
  `operate_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  PRIMARY KEY (`id`),
  KEY `idx_audit_user` (`user_id`,`operate_time`),
  KEY `idx_audit_module` (`module`,`operate_time`),
  KEY `idx_audit_ip` (`ip`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='全量审计日志表';

-- 13. 哈希链防篡改存证表（轻量级 Hash Chain）
DROP TABLE IF EXISTS `sys_hash_chain`;
CREATE TABLE `sys_hash_chain` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `block_seq`     BIGINT UNSIGNED NOT NULL COMMENT '链上序号(全局递增)',
  `prev_hash`     CHAR(64) NOT NULL COMMENT '前一区块哈希(SHA256), 创世块为全0',
  `data_hash`     CHAR(64) NOT NULL COMMENT '本区块数据哈希',
  `biz_type`      VARCHAR(32) NOT NULL COMMENT '业务类型: CARBON_RESULT/CARBON_REPORT/PASSPORT/PACKAGE',
  `biz_id`        BIGINT UNSIGNED NOT NULL COMMENT '业务id',
  `biz_no`        VARCHAR(64) DEFAULT NULL COMMENT '业务编号(冗余便于检索)',
  `payload_json`  JSON DEFAULT NULL COMMENT '存证摘要载荷(关键字段快照)',
  `operator_id`   BIGINT UNSIGNED DEFAULT NULL COMMENT '触发操作人id',
  `create_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上链时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_chain_seq` (`block_seq`),
  UNIQUE KEY `uk_chain_biz` (`biz_type`,`biz_id`,`block_seq`),
  KEY `idx_chain_biz` (`biz_type`,`biz_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='哈希链防篡改存证表';

-- 14. 系统监控指标表（监控看板数据源）
DROP TABLE IF EXISTS `sys_server_metric`;
CREATE TABLE `sys_server_metric` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `metric_type`    VARCHAR(32) NOT NULL COMMENT '指标类型: CPU/MEM/DISK/ONLINE_USER/API_QPS',
  `metric_value`   DECIMAL(16,4) DEFAULT NULL COMMENT '指标值',
  `metric_detail`  JSON DEFAULT NULL COMMENT '明细(JSON)',
  `collect_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '采集时间',
  PRIMARY KEY (`id`),
  KEY `idx_metric_type_time` (`metric_type`,`collect_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统监控指标表';

-- ============================================================================
-- 三、企业域：产品 / 工序设施 / 活动数据 / 化验单(OCR)
-- ============================================================================

-- 15. 企业产品表（碳足迹核算对象）
DROP TABLE IF EXISTS `ent_product`;
CREATE TABLE `ent_product` (
  `id`               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `org_id`           BIGINT UNSIGNED NOT NULL COMMENT '企业机构id',
  `product_code`     VARCHAR(64) DEFAULT NULL COMMENT '产品编码',
  `product_name`     VARCHAR(128) NOT NULL COMMENT '产品名称',
  `product_category` VARCHAR(64) DEFAULT NULL COMMENT '产品大类: 原煤/精煤/三元前驱体/磷酸铁锂...',
  `function_unit`    VARCHAR(64) DEFAULT NULL COMMENT '功能单位: 1t/1kWh/1kg',
  `annual_output`    DECIMAL(18,4) DEFAULT NULL COMMENT '年产量(功能单位)',
  `production_line`  VARCHAR(128) DEFAULT NULL COMMENT '产线/矿井',
  `status`           VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED/DISABLED',
  `create_time`      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`          TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_product_org` (`org_id`),
  KEY `idx_product_code` (`org_id`,`product_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='企业产品表';

-- 16. 工序/设施表（核算边界内的工序或设备）
DROP TABLE IF EXISTS `ent_facility`;
CREATE TABLE `ent_facility` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `org_id`        BIGINT UNSIGNED NOT NULL COMMENT '企业机构id',
  `product_id`    BIGINT UNSIGNED DEFAULT NULL COMMENT '所属产品id',
  `facility_code` VARCHAR(64) DEFAULT NULL COMMENT '工序/设施编码',
  `facility_name` VARCHAR(128) NOT NULL COMMENT '工序/设施名称: 采掘/洗选/干燥/焙烧/烧结...',
  `facility_type` VARCHAR(32) DEFAULT NULL COMMENT '类型: 能源使用/工艺排放/运输',
  `energy_type`   VARCHAR(32) DEFAULT NULL COMMENT '主要能源类型',
  `capacity`      DECIMAL(18,4) DEFAULT NULL COMMENT '产能/功率',
  `location`      VARCHAR(255) DEFAULT NULL COMMENT '位置',
  `status`        VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED/DISABLED',
  `create_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`       TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_facility_org` (`org_id`),
  KEY `idx_facility_product` (`product_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='工序/设施表';

-- 17. 碳活动数据表（能源/物料/运输/工艺/废弃物统一采集）
DROP TABLE IF EXISTS `ent_activity_data`;
CREATE TABLE `ent_activity_data` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `org_id`         BIGINT UNSIGNED NOT NULL COMMENT '企业机构id',
  `product_id`     BIGINT UNSIGNED DEFAULT NULL COMMENT '产品id',
  `facility_id`    BIGINT UNSIGNED DEFAULT NULL COMMENT '工序/设施id',
  `period_type`    VARCHAR(16) NOT NULL COMMENT '周期类型: MONTH月/YEAR年',
  `period`         VARCHAR(16) NOT NULL COMMENT '周期值: 2026-11 或 2026',
  `activity_type`  VARCHAR(32) NOT NULL COMMENT '活动类型: ENERGY能源/MATERIAL原辅料/TRANSPORT运输/PROCESS工艺/WASTE废弃物',
  `activity_name`  VARCHAR(128) NOT NULL COMMENT '活动名称: 电力/柴油/天然气/原煤/石灰石...',
  `quantity`       DECIMAL(18,6) NOT NULL COMMENT '消耗量/用量',
  `unit`           VARCHAR(16) NOT NULL COMMENT '计量单位: t/万kWh/m3/km',
  `data_source`    VARCHAR(16) NOT NULL DEFAULT 'MANUAL' COMMENT '来源: MANUAL手工/METER抄表/OCR化验单/SUPPLY供应链',
  `source_ref`     VARCHAR(64) DEFAULT NULL COMMENT '来源单据号',
  `factor_id`      BIGINT UNSIGNED DEFAULT NULL COMMENT '采用的排放因子id(emission_factor)',
  `factor_value`   DECIMAL(18,6) DEFAULT NULL COMMENT '因子值快照(kgCO2e/unit)',
  `gwp`            DECIMAL(18,6) DEFAULT NULL COMMENT 'GWP折算系数',
  `emission_co2e`  DECIMAL(18,6) DEFAULT NULL COMMENT '该条活动数据碳排放(kgCO2e)',
  `scope`          VARCHAR(8) DEFAULT NULL COMMENT '排放范围: 1/2/3',
  `data_status`    VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT草稿/SUBMITTED已提交/CONFIRMED已确认',
  `submit_time`    DATETIME DEFAULT NULL COMMENT '提交时间',
  `create_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by`      BIGINT UNSIGNED DEFAULT NULL COMMENT '创建人id',
  `deleted`        TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_act_org_period` (`org_id`,`period`),
  KEY `idx_act_type` (`activity_type`),
  KEY `idx_act_product` (`product_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='碳活动数据表';

-- 18. 化验单主表（OCR 识别对象）
DROP TABLE IF EXISTS `lab_report`;
CREATE TABLE `lab_report` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `org_id`          BIGINT UNSIGNED NOT NULL COMMENT '企业机构id',
  `report_no`       VARCHAR(64) DEFAULT NULL COMMENT '化验单编号',
  `report_name`     VARCHAR(128) NOT NULL COMMENT '化验单名称',
  `sample_type`     VARCHAR(64) DEFAULT NULL COMMENT '样品类型: 原煤/煤矸石/碳酸锂/前驱体',
  `sample_date`     DATE DEFAULT NULL COMMENT '取样日期',
  `test_date`       DATE DEFAULT NULL COMMENT '化验日期',
  `lab_name`        VARCHAR(128) DEFAULT NULL COMMENT '化验机构',
  `file_id`         BIGINT UNSIGNED DEFAULT NULL COMMENT '原始图片文件id(sys_file)',
  `ocr_engine`      VARCHAR(16) DEFAULT NULL COMMENT '识别引擎: ALIYUN/PADDLE',
  `ocr_result_json` JSON DEFAULT NULL COMMENT 'OCR原始结构化结果',
  `ocr_confidence`  DECIMAL(6,4) DEFAULT NULL COMMENT '识别置信度',
  `parse_status`    VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING待识别/PARSING识别中/PARSED待复核/CONFIRMED已入库/FAILED失败',
  `confirm_by`      BIGINT UNSIGNED DEFAULT NULL COMMENT '复核人id',
  `confirm_time`    DATETIME DEFAULT NULL COMMENT '复核时间',
  `create_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`         TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_lab_org` (`org_id`,`create_time`),
  KEY `idx_lab_status` (`parse_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='化验单主表';

-- 19. 化验单明细表（OCR 抽取的结构化字段）
DROP TABLE IF EXISTS `lab_report_item`;
CREATE TABLE `lab_report_item` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `report_id`    BIGINT UNSIGNED NOT NULL COMMENT '化验单id',
  `item_name`    VARCHAR(64) NOT NULL COMMENT '指标名称: 低位发热量/含碳量/水分/灰分/挥发分/硫分/氧化锂含量...',
  `item_value`   DECIMAL(18,6) DEFAULT NULL COMMENT '指标值',
  `unit`         VARCHAR(32) DEFAULT NULL COMMENT '单位: MJ/kg/%， %等',
  `test_method`  VARCHAR(128) DEFAULT NULL COMMENT '检测标准/方法',
  `confidence`   DECIMAL(6,4) DEFAULT NULL COMMENT '该字段识别置信度',
  `manual_fixed` TINYINT NOT NULL DEFAULT 0 COMMENT '是否人工修正: 0否/1是',
  `create_time`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_lab_item_report` (`report_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='化验单明细表';

-- ============================================================================
-- 四、企业域：供应链协同 / 因子库 / 核算 / 报告 / 数据包 / 护照申请
-- ============================================================================

-- 20. 供应链伙伴表（供应商/客户）
DROP TABLE IF EXISTS `sc_supplier`;
CREATE TABLE `sc_supplier` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `org_id`        BIGINT UNSIGNED NOT NULL COMMENT '本企业机构id',
  `partner_type`  VARCHAR(16) NOT NULL COMMENT '伙伴类型: SUPPLIER供应商/CUSTOMER客户',
  `name`          VARCHAR(128) NOT NULL COMMENT '伙伴名称',
  `credit_code`   VARCHAR(64) DEFAULT NULL COMMENT '统一社会信用代码',
  `contact_name`  VARCHAR(64) DEFAULT NULL COMMENT '联系人',
  `contact_phone` VARCHAR(32) DEFAULT NULL COMMENT '联系电话',
  `material_scope` VARCHAR(255) DEFAULT NULL COMMENT '供应/采购物料范围',
  `region`        VARCHAR(64) DEFAULT NULL COMMENT '所在地',
  `status`        VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED/DISABLED',
  `create_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`       TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_sc_partner_org` (`org_id`,`partner_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='供应链伙伴表';

-- 21. 物料流转表（供应链协同数据）
DROP TABLE IF EXISTS `sc_material_flow`;
CREATE TABLE `sc_material_flow` (
  `id`                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `org_id`            BIGINT UNSIGNED NOT NULL COMMENT '本企业机构id',
  `partner_id`        BIGINT UNSIGNED NOT NULL COMMENT '伙伴id',
  `flow_type`         VARCHAR(8) NOT NULL COMMENT '流向: IN采购/OUT销售',
  `material_name`     VARCHAR(128) NOT NULL COMMENT '物料名称',
  `quantity`          DECIMAL(18,6) NOT NULL COMMENT '数量',
  `unit`              VARCHAR(16) NOT NULL COMMENT '单位',
  `period`            VARCHAR(16) NOT NULL COMMENT '周期: 2026-11/2026',
  `transport_mode`    VARCHAR(32) DEFAULT NULL COMMENT '运输方式: 公路/铁路/水运',
  `transport_distance` DECIMAL(18,4) DEFAULT NULL COMMENT '运输距离(km)',
  `allocated_emission` DECIMAL(18,6) DEFAULT NULL COMMENT '分摊/关联碳排放(kgCO2e)',
  `status`            VARCHAR(16) NOT NULL DEFAULT 'CONFIRMED' COMMENT 'DRAFT/CONFIRMED',
  `create_time`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`           TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_flow_org_period` (`org_id`,`period`),
  KEY `idx_flow_partner` (`partner_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='供应链物料流转表';

-- 22. 供应链协同任务表
DROP TABLE IF EXISTS `sc_collab_task`;
CREATE TABLE `sc_collab_task` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `org_id`      BIGINT UNSIGNED NOT NULL COMMENT '发起企业id',
  `partner_id`  BIGINT UNSIGNED DEFAULT NULL COMMENT '协同伙伴id',
  `task_type`   VARCHAR(32) NOT NULL COMMENT '任务类型: DATA_COLLECT数据收集/CONFIRM确认/FEEDBACK反馈',
  `title`       VARCHAR(128) NOT NULL COMMENT '标题',
  `content`     TEXT DEFAULT NULL COMMENT '内容',
  `deadline`    DATETIME DEFAULT NULL COMMENT '截止时间',
  `status`      VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING待处理/DOING处理中/DONE已完成/OVERDUE已逾期',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`     TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_collab_org` (`org_id`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='供应链协同任务表';

-- 23. 排放因子库表（省级因子库，含企业自定义）
DROP TABLE IF EXISTS `emission_factor`;
CREATE TABLE `emission_factor` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `factor_code`  VARCHAR(64) NOT NULL COMMENT '因子编码',
  `factor_name`  VARCHAR(128) NOT NULL COMMENT '因子名称: 电力/柴油/天然气/原煤低位发热量...',
  `category`     VARCHAR(32) NOT NULL COMMENT '类别: ENERGY/MATERIAL/TRANSPORT/PROCESS/WASTE',
  `factor_value` DECIMAL(18,6) NOT NULL COMMENT '排放因子值(kgCO2e/unit)',
  `unit`         VARCHAR(32) NOT NULL COMMENT '单位',
  `scope`        VARCHAR(8) DEFAULT NULL COMMENT '排放范围: 1/2/3',
  `factor_year`  INT DEFAULT NULL COMMENT '因子发布年度（全国/省级口径按年更新）',
  `geo_scope`    VARCHAR(32) DEFAULT NULL COMMENT '地域口径: NATIONAL全国/PROVINCE_GZ贵州/REGIONAL区域电网/CBAM_DEFAULT欧盟默认',
  `version`      VARCHAR(32) NOT NULL DEFAULT 'V1.0' COMMENT '版本号',
  `source_org`   VARCHAR(64) DEFAULT NULL COMMENT '来源机构/标准: 国家发改委/IPCC/省级实测...',
  `owner_org_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '归属机构id(NULL为平台/省厅统一下发)',
  `data_scope`   VARCHAR(16) NOT NULL DEFAULT 'PLATFORM' COMMENT '数据范围: PLATFORM平台/GOV省厅/ENTERPRISE企业',
  `valid_from`   DATE DEFAULT NULL COMMENT '生效日期',
  `valid_to`     DATE DEFAULT NULL COMMENT '失效日期',
  `status`       VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING待审核/EFFECTIVE生效/EXPIRED失效',
  `audit_by`     BIGINT UNSIGNED DEFAULT NULL COMMENT '审核人id',
  `audit_time`   DATETIME DEFAULT NULL COMMENT '审核时间',
  `create_time`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`      TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_factor_code_ver` (`factor_code`,`version`),
  KEY `idx_factor_category` (`category`),
  KEY `idx_factor_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='排放因子库表';

-- 24. 碳核算任务表
DROP TABLE IF EXISTS `carbon_task`;
CREATE TABLE `carbon_task` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `task_no`         VARCHAR(64) NOT NULL COMMENT '核算任务编号',
  `org_id`          BIGINT UNSIGNED NOT NULL COMMENT '企业机构id',
  `product_id`      BIGINT UNSIGNED DEFAULT NULL COMMENT '产品id',
  `facility_id`     BIGINT UNSIGNED DEFAULT NULL COMMENT '工序/设施id(选填)',
  `period_type`     VARCHAR(16) NOT NULL COMMENT '周期类型: MONTH/YEAR',
  `period`          VARCHAR(16) NOT NULL COMMENT '核算周期: 2026-11 或 2026',
  `method`          VARCHAR(32) NOT NULL DEFAULT 'ISO14067' COMMENT '核算方法: GB_T_32150/GB_T_32151/发电设施指南/ISO14064-1/ISO14067/PAS2050/GHG_PROTOCOL/CBAM/EPD',
  `boundary`        VARCHAR(255) DEFAULT NULL COMMENT '系统边界描述',
  `total_co2e`      DECIMAL(18,6) DEFAULT NULL COMMENT '总排放(kgCO2e)',
  `co2e_per_unit`   DECIMAL(18,6) DEFAULT NULL COMMENT '单位产品碳足迹(kgCO2e/功能单位)',
  `scope1_co2e`     DECIMAL(18,6) DEFAULT NULL COMMENT '范围一(kgCO2e)',
  `scope2_co2e`     DECIMAL(18,6) DEFAULT NULL COMMENT '范围二(kgCO2e)',
  `scope3_co2e`     DECIMAL(18,6) DEFAULT NULL COMMENT '范围三(kgCO2e)',
  `calc_status`     VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT草稿/CALCULATING核算中/CALCULATED已核算/SUBMITTED已提交/REJECTED退回',
  `calc_log`        JSON DEFAULT NULL COMMENT '核算过程日志',
  `create_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by`       BIGINT UNSIGNED DEFAULT NULL COMMENT '创建人id',
  `deleted`         TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_task_no` (`task_no`),
  KEY `idx_task_org_period` (`org_id`,`period`),
  KEY `idx_task_status` (`calc_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='碳核算任务表';

-- 25. 核算结果明细表
DROP TABLE IF EXISTS `carbon_result_item`;
CREATE TABLE `carbon_result_item` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `task_id`      BIGINT UNSIGNED NOT NULL COMMENT '核算任务id',
  `item_type`    VARCHAR(32) NOT NULL COMMENT '明细类型: 消耗项/排放源/范围汇总',
  `item_name`    VARCHAR(128) NOT NULL COMMENT '明细名称',
  `quantity`     DECIMAL(18,6) DEFAULT NULL COMMENT '活动数据量',
  `unit`         VARCHAR(16) DEFAULT NULL COMMENT '单位',
  `factor_id`    BIGINT UNSIGNED DEFAULT NULL COMMENT '因子id',
  `factor_value` DECIMAL(18,6) DEFAULT NULL COMMENT '因子值',
  `co2e`         DECIMAL(18,6) DEFAULT NULL COMMENT '碳排放(kgCO2e)',
  `ratio`        DECIMAL(7,4) DEFAULT NULL COMMENT '占比(0-1)',
  `scope`        VARCHAR(8) DEFAULT NULL COMMENT '排放范围: 1/2/3',
  PRIMARY KEY (`id`),
  KEY `idx_result_task` (`task_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='核算结果明细表';

-- 26. 碳排放核算报告表
DROP TABLE IF EXISTS `carbon_report`;
CREATE TABLE `carbon_report` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `report_no`       VARCHAR(64) NOT NULL COMMENT '报告编号',
  `org_id`          BIGINT UNSIGNED NOT NULL COMMENT '企业机构id',
  `task_id`         BIGINT UNSIGNED NOT NULL COMMENT '核算任务id',
  `product_id`      BIGINT UNSIGNED DEFAULT NULL COMMENT '产品id',
  `report_name`     VARCHAR(128) NOT NULL COMMENT '报告名称',
  `report_type`     VARCHAR(32) DEFAULT NULL COMMENT '报告类型: CARBON_FOOTPRINT/ANNUAL_GHG',
  `period`          VARCHAR(16) NOT NULL COMMENT '核算周期',
  `total_co2e`      DECIMAL(18,6) DEFAULT NULL COMMENT '总排放(kgCO2e)',
  `intensity`       DECIMAL(18,6) DEFAULT NULL COMMENT '碳强度(kgCO2e/功能单位)',
  `echarts_config`  JSON DEFAULT NULL COMMENT '图表配置(复现可视化)',
  `report_file_id`  BIGINT UNSIGNED DEFAULT NULL COMMENT '报告文件id(sys_file)',
  `status`          VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/GENERATING/PUBLISHED',
  `hash_value`      CHAR(64) DEFAULT NULL COMMENT '报告哈希值(防篡改)',
  `generate_time`   DATETIME DEFAULT NULL COMMENT '生成时间',
  `create_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by`       BIGINT UNSIGNED DEFAULT NULL COMMENT '创建人id',
  `deleted`         TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_report_no` (`report_no`),
  KEY `idx_report_org` (`org_id`,`period`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='碳排放核算报告表';

-- 27. 出海合规数据包表
DROP TABLE IF EXISTS `data_package`;
CREATE TABLE `data_package` (
  `id`               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `package_no`       VARCHAR(64) NOT NULL COMMENT '数据包编号',
  `org_id`           BIGINT UNSIGNED NOT NULL COMMENT '企业机构id',
  `product_id`       BIGINT UNSIGNED DEFAULT NULL COMMENT '产品id',
  `name`             VARCHAR(128) NOT NULL COMMENT '数据包名称',
  `package_type`     VARCHAR(32) NOT NULL COMMENT '合规类型: CBAM/EU_BATTERY/EPD/GENERAL',
  `target_region`    VARCHAR(64) DEFAULT NULL COMMENT '目标地区: 欧盟/美国/德国...',
  `standard`         VARCHAR(64) DEFAULT NULL COMMENT '适用标准: CBAM实施条例/欧盟电池法案...',
  `period`           VARCHAR(16) NOT NULL COMMENT '数据周期',
  `package_file_id`  BIGINT UNSIGNED DEFAULT NULL COMMENT '打包文件id(zip)',
  `encrypt_flag`     TINYINT NOT NULL DEFAULT 1 COMMENT '是否加密: 0否/1是',
  `hash_value`       CHAR(64) DEFAULT NULL COMMENT '包哈希值',
  `status`           VARCHAR(16) NOT NULL DEFAULT 'BUILDING' COMMENT 'BUILDING组装中/BUILT已生成/SUBMITTED已提交/REVIEWING核查中/RETURNED退回/PASSED通过',
  `submit_time`      DATETIME DEFAULT NULL COMMENT '提交时间',
  `create_time`      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by`        BIGINT UNSIGNED DEFAULT NULL COMMENT '创建人id',
  `deleted`          TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_package_no` (`package_no`),
  KEY `idx_package_org` (`org_id`,`package_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='出海合规数据包表';

-- 28. 数据包明细表
DROP TABLE IF EXISTS `data_package_item`;
CREATE TABLE `data_package_item` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `package_id`  BIGINT UNSIGNED NOT NULL COMMENT '数据包id',
  `item_type`   VARCHAR(32) NOT NULL COMMENT '明细类型: REPORT报告/ACTIVITY活动数据/FACTOR因子/SUPPLY供应链/CERT凭证',
  `item_name`   VARCHAR(128) DEFAULT NULL COMMENT '明细名称',
  `ref_type`    VARCHAR(32) DEFAULT NULL COMMENT '引用对象类型: carbon_report/ent_activity_data/emission_factor/sc_material_flow',
  `ref_id`      BIGINT UNSIGNED DEFAULT NULL COMMENT '引用对象id',
  `include_flag` TINYINT NOT NULL DEFAULT 1 COMMENT '是否纳入: 0否/1是',
  PRIMARY KEY (`id`),
  KEY `idx_pkg_item` (`package_id`,`item_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='数据包明细表';

-- 29. 碳足迹护照申请表（双轨流程：省厅初审 → 第三方核查）
DROP TABLE IF EXISTS `passport_application`;
CREATE TABLE `passport_application` (
  `id`                 BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `application_no`     VARCHAR(64) NOT NULL COMMENT '申请编号',
  `org_id`             BIGINT UNSIGNED NOT NULL COMMENT '申请企业id',
  `product_id`         BIGINT UNSIGNED DEFAULT NULL COMMENT '产品id',
  `data_package_id`    BIGINT UNSIGNED DEFAULT NULL COMMENT '数据包id',
  `apply_type`         VARCHAR(32) NOT NULL COMMENT '申请类型: CBAM/EU_BATTERY/CARBON_FOOTPRINT',
  `apply_desc`         TEXT DEFAULT NULL COMMENT '申请说明',
  `status`             VARCHAR(20) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT草稿/PENDING_GOV待省厅初审/GOV_REJECTED省厅退回/PENDING_AGENCY待核查/AGENCY_REJECTED核查退回/APPROVED复核通过/ISSUED已签发/REJECTED驳回',
  `gov_reviewer_id`    BIGINT UNSIGNED DEFAULT NULL COMMENT '省厅初审人id',
  `gov_review_time`    DATETIME DEFAULT NULL COMMENT '省厅初审时间',
  `gov_review_comment` TEXT DEFAULT NULL COMMENT '省厅初审意见',
  `agency_id`          BIGINT UNSIGNED DEFAULT NULL COMMENT '核查机构id',
  `agency_reviewer_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '第三方复核人id',
  `submit_time`        DATETIME DEFAULT NULL COMMENT '提交时间',
  `issued_time`        DATETIME DEFAULT NULL COMMENT '签发时间',
  `create_time`        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by`          BIGINT UNSIGNED DEFAULT NULL COMMENT '创建人id',
  `deleted`            TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_app_no` (`application_no`),
  KEY `idx_app_org` (`org_id`,`status`),
  KEY `idx_app_agency` (`agency_id`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='碳足迹护照申请表';

-- 30. 碳足迹护照表（已签发护照 + 防伪二维码）
DROP TABLE IF EXISTS `carbon_passport`;
CREATE TABLE `carbon_passport` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `passport_no`     VARCHAR(64) NOT NULL COMMENT '护照编号',
  `application_id`  BIGINT UNSIGNED NOT NULL COMMENT '申请id',
  `org_id`          BIGINT UNSIGNED NOT NULL COMMENT '企业id',
  `product_id`      BIGINT UNSIGNED DEFAULT NULL COMMENT '产品id',
  `product_name`    VARCHAR(128) DEFAULT NULL COMMENT '产品名称(签发快照)',
  `standard`        VARCHAR(64) DEFAULT NULL COMMENT '签发标准',
  `total_co2e`      DECIMAL(18,6) DEFAULT NULL COMMENT '核证总排放(kgCO2e)',
  `intensity`       DECIMAL(18,6) DEFAULT NULL COMMENT '碳足迹强度(kgCO2e/功能单位)',
  `valid_from`      DATE DEFAULT NULL COMMENT '有效期起',
  `valid_to`        DATE DEFAULT NULL COMMENT '有效期止',
  `verify_token`    VARCHAR(64) NOT NULL COMMENT '验真令牌(二维码内容)',
  `qr_img_file_id`  BIGINT UNSIGNED DEFAULT NULL COMMENT '二维码图片文件id',
  `passport_file_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '护照文件id(pdf/png)',
  `seal_img_url`    VARCHAR(255) DEFAULT NULL COMMENT '签发印章地址',
  `signer_name`     VARCHAR(64) DEFAULT NULL COMMENT '签发人姓名',
  `hash_value`      CHAR(64) DEFAULT NULL COMMENT '护照哈希值',
  `status`          VARCHAR(16) NOT NULL DEFAULT 'VALID' COMMENT 'VALID有效/EXPIRED过期/REVOKED吊销',
  `issue_time`      DATETIME NOT NULL COMMENT '签发时间',
  `create_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_passport_no` (`passport_no`),
  UNIQUE KEY `uk_passport_token` (`verify_token`),
  KEY `idx_passport_org` (`org_id`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='碳足迹护照表';

-- ============================================================================
-- 五、AI 域：AI 碳管家对话 / OCR 任务
-- ============================================================================

-- 31. AI 对话会话表
DROP TABLE IF EXISTS `ai_conversation`;
CREATE TABLE `ai_conversation` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '用户id',
  `org_id`      BIGINT UNSIGNED DEFAULT NULL COMMENT '机构id',
  `session_id`  VARCHAR(64) NOT NULL COMMENT '会话标识(前端维护)',
  `title`       VARCHAR(128) DEFAULT NULL COMMENT '会话标题',
  `model`       VARCHAR(64) DEFAULT NULL COMMENT '使用模型: qwen-plus...',
  `status`      VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/CLOSED',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_conv_user` (`user_id`,`create_time`),
  KEY `idx_conv_session` (`session_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI对话会话表';

-- 32. AI 对话消息表
DROP TABLE IF EXISTS `ai_message`;
CREATE TABLE `ai_message` (
  `id`               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `conversation_id`  BIGINT UNSIGNED NOT NULL COMMENT '会话id',
  `role`             VARCHAR(16) NOT NULL COMMENT '角色: USER/ASSISTANT/SYSTEM',
  `content`          MEDIUMTEXT NOT NULL COMMENT '消息内容',
  `model`            VARCHAR(64) DEFAULT NULL COMMENT '模型',
  `prompt_tokens`    INT DEFAULT NULL COMMENT '输入token数',
  `completion_tokens` INT DEFAULT NULL COMMENT '输出token数',
  `latency_ms`       INT DEFAULT NULL COMMENT '响应耗时(毫秒)',
  `error_msg`        VARCHAR(500) DEFAULT NULL COMMENT '错误信息',
  `create_time`      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_msg_conv` (`conversation_id`,`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI对话消息表';

-- 33. OCR 识别任务表（异步解耦，供化验单等业务调用）
DROP TABLE IF EXISTS `ocr_task`;
CREATE TABLE `ocr_task` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `org_id`       BIGINT UNSIGNED DEFAULT NULL COMMENT '机构id',
  `file_id`      BIGINT UNSIGNED NOT NULL COMMENT '待识别文件id(sys_file)',
  `biz_type`     VARCHAR(32) NOT NULL DEFAULT 'LAB_REPORT' COMMENT '业务类型: LAB_REPORT...',
  `biz_id`       BIGINT UNSIGNED DEFAULT NULL COMMENT '关联业务id(lab_report.id)',
  `engine`       VARCHAR(16) NOT NULL DEFAULT 'ALIYUN' COMMENT '引擎: ALIYUN/PADDLE',
  `doc_type`     VARCHAR(32) DEFAULT NULL COMMENT '文档类型: 表格/全文',
  `status`       VARCHAR(16) NOT NULL DEFAULT 'QUEUED' COMMENT 'QUEUED排队/RUNNING处理中/SUCCESS成功/FAILED失败',
  `result_json`  JSON DEFAULT NULL COMMENT '识别结果',
  `error_msg`    VARCHAR(500) DEFAULT NULL COMMENT '错误信息',
  `duration_ms`  INT DEFAULT NULL COMMENT '耗时(毫秒)',
  `create_time`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `finish_time`  DATETIME DEFAULT NULL COMMENT '完成时间',
  PRIMARY KEY (`id`),
  KEY `idx_ocr_biz` (`biz_type`,`biz_id`),
  KEY `idx_ocr_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='OCR识别任务表';

-- ============================================================================
-- 六、省厅监管域：初审台 / 异常预警 / 核查任务 / H5 打卡
-- ============================================================================

-- 34. 智能初审任务表
DROP TABLE IF EXISTS `gov_review_task`;
CREATE TABLE `gov_review_task` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `task_no`        VARCHAR(64) NOT NULL COMMENT '初审任务编号',
  `data_type`      VARCHAR(20) NOT NULL COMMENT '待审数据类型: APPLICATION护照申请/PACKAGE数据包/REPORT报告',
  `source_org_id`  BIGINT UNSIGNED NOT NULL COMMENT '来源企业id',
  `source_biz_id`  BIGINT UNSIGNED NOT NULL COMMENT '来源业务id',
  `status`         VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING待审/AUTO_PASS自动通过/ALERT有预警/PASS人工通过/REJECT退回',
  `rule_hits`      JSON DEFAULT NULL COMMENT '命中的规则(JSON)',
  `anomaly_count`  INT NOT NULL DEFAULT 0 COMMENT '异常项数量',
  `reviewer_id`    BIGINT UNSIGNED DEFAULT NULL COMMENT '人工审核人id',
  `review_comment` TEXT DEFAULT NULL COMMENT '审核意见',
  `review_time`    DATETIME DEFAULT NULL COMMENT '审核时间',
  `create_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_review_task_no` (`task_no`),
  KEY `idx_review_status` (`status`,`create_time`),
  KEY `idx_review_source` (`source_org_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='智能初审任务表';

-- 35. 异常数据预警记录表
DROP TABLE IF EXISTS `gov_anomaly_alert`;
CREATE TABLE `gov_anomaly_alert` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `alert_no`       VARCHAR(64) NOT NULL COMMENT '预警编号',
  `org_id`         BIGINT UNSIGNED NOT NULL COMMENT '企业id',
  `data_type`      VARCHAR(20) NOT NULL COMMENT '数据对象: ACTIVITY/REPORT/PACKAGE/APPLICATION',
  `data_id`        BIGINT UNSIGNED NOT NULL COMMENT '数据对象id',
  `rule_code`      VARCHAR(64) NOT NULL COMMENT '命中的规则编码',
  `alert_level`    VARCHAR(8) NOT NULL DEFAULT 'LOW' COMMENT '级别: LOW/MEDIUM/HIGH',
  `alert_desc`     VARCHAR(500) DEFAULT NULL COMMENT '预警描述',
  `compare_desc`   TEXT DEFAULT NULL COMMENT '比对详情(阈值vs实际)',
  `status`         VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING待处理/HANDLED已处理/IGNORED已忽略',
  `handler_id`     BIGINT UNSIGNED DEFAULT NULL COMMENT '处理人id',
  `handle_time`    DATETIME DEFAULT NULL COMMENT '处理时间',
  `create_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_alert_no` (`alert_no`),
  KEY `idx_alert_org_status` (`org_id`,`status`),
  KEY `idx_alert_level` (`alert_level`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='异常数据预警记录表';

-- 36. 线下核查任务表（派发至执法员/核查员）
DROP TABLE IF EXISTS `gov_inspection_task`;
CREATE TABLE `gov_inspection_task` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `task_no`      VARCHAR(64) NOT NULL COMMENT '核查任务编号',
  `title`        VARCHAR(128) NOT NULL COMMENT '任务标题',
  `org_id`       BIGINT UNSIGNED NOT NULL COMMENT '被核查企业id',
  `type`         VARCHAR(32) NOT NULL COMMENT '任务类型: 数据核查/现场执法/飞检',
  `leader_id`    BIGINT UNSIGNED DEFAULT NULL COMMENT '派发人id',
  `executor_id`  BIGINT UNSIGNED NOT NULL COMMENT '执行人id',
  `plan_start`   DATETIME DEFAULT NULL COMMENT '计划开始时间',
  `plan_end`     DATETIME DEFAULT NULL COMMENT '计划结束时间',
  `address`      VARCHAR(255) DEFAULT NULL COMMENT '核查地址',
  `lng`          DECIMAL(11,7) DEFAULT NULL COMMENT '目标经度(网点)',
  `lat`          DECIMAL(10,7) DEFAULT NULL COMMENT '目标纬度',
  `radius_m`     INT DEFAULT NULL COMMENT '有效打卡半径(米)',
  `desc`         TEXT DEFAULT NULL COMMENT '任务说明',
  `status`       VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING待接收/DOING进行中/DONE已完成/OVERDUE已逾期/CANCELED已取消',
  `finish_time`  DATETIME DEFAULT NULL COMMENT '完成时间',
  `create_time`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`      TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_inspection_no` (`task_no`),
  KEY `idx_inspection_executor` (`executor_id`,`status`),
  KEY `idx_inspection_org` (`org_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='线下核查任务表';

-- 37. 执法打卡记录表（H5 GPS + 拍照）
DROP TABLE IF EXISTS `gov_checkin_record`;
CREATE TABLE `gov_checkin_record` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `task_id`      BIGINT UNSIGNED NOT NULL COMMENT '核查任务id',
  `user_id`      BIGINT UNSIGNED NOT NULL COMMENT '打卡人id',
  `checkin_time` DATETIME NOT NULL COMMENT '打卡时间',
  `lng`          DECIMAL(11,7) NOT NULL COMMENT '经度',
  `lat`          DECIMAL(10,7) NOT NULL COMMENT '纬度',
  `accuracy`     DECIMAL(10,2) DEFAULT NULL COMMENT '定位精度(米)',
  `address`      VARCHAR(255) DEFAULT NULL COMMENT '逆地理编码地址【外部API:MAP】',
  `distance_m`   DECIMAL(12,2) DEFAULT NULL COMMENT '与目标点距离(米)',
  `photo_file_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '现场照片文件id(sys_file)',
  `device_info`  VARCHAR(255) DEFAULT NULL COMMENT '设备信息',
  `status`       VARCHAR(16) NOT NULL DEFAULT 'VALID' COMMENT 'VALID有效打卡/OFFSITE离场打卡/ABNORMAL异常',
  `create_time`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_checkin_task` (`task_id`),
  KEY `idx_checkin_user` (`user_id`,`checkin_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='执法打卡记录表';

-- ============================================================================
-- 七、第三方核查机构域：国际合规复核
-- ============================================================================

-- 38. 国际合规复核表
DROP TABLE IF EXISTS `agency_review`;
CREATE TABLE `agency_review` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `review_no`       VARCHAR(64) NOT NULL COMMENT '复核编号',
  `application_id`  BIGINT UNSIGNED NOT NULL COMMENT '护照申请id',
  `package_id`      BIGINT UNSIGNED DEFAULT NULL COMMENT '数据包id',
  `agency_id`       BIGINT UNSIGNED NOT NULL COMMENT '核查机构id',
  `reviewer_id`     BIGINT UNSIGNED DEFAULT NULL COMMENT '复核人id',
  `standard`        VARCHAR(64) DEFAULT NULL COMMENT '复核标准: ISO14067/CBAM/EU_BATTERY',
  `conclusion`      VARCHAR(16) DEFAULT NULL COMMENT '结论: PASS通过/FAIL不通过',
  `score`           DECIMAL(6,2) DEFAULT NULL COMMENT '评分(选填)',
  `checklist_json`  JSON DEFAULT NULL COMMENT '核对清单逐项结论',
  `review_comment`  TEXT DEFAULT NULL COMMENT '复核意见',
  `status`          VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING待复核/REVIEWING复核中/DONE已完成',
  `review_time`     DATETIME DEFAULT NULL COMMENT '复核完成时间',
  `create_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agency_review_no` (`review_no`),
  KEY `idx_agency_review_app` (`application_id`),
  KEY `idx_agency_review_org` (`agency_id`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='国际合规复核表';

-- ============================================================================
-- 八、初始数据（角色种子，其余字典在系统初始化脚本中按需导入）
-- ============================================================================
INSERT INTO `sys_role` (`role_code`,`role_name`,`role_type`,`data_scope`,`remark`) VALUES
  ('SUPER_ADMIN','超级管理员','ADMIN','ALL','平台最高权限，RBAC/监控/审计/哈希链'),
  ('GOV_ADMIN','省厅管理员','GOV','ALL','省厅监管端管理'),
  ('GOV_REVIEWER','省厅审核员','GOV','REGION','智能初审台操作'),
  ('GOV_INSPECTOR','省厅执法员','GOV','SELF','核查任务执行与H5打卡'),
  ('AGENCY_REVIEWER','第三方核查员','AGENCY','SELF','国际合规复核'),
  ('ENT_ADMIN','企业管理员','ENTERPRISE','ORG','企业管理端'),
  ('ENT_USER','企业用户','ENTERPRISE','SELF','企业填报/查看');

INSERT INTO `sys_config` (`config_key`,`config_value`,`config_desc`,`is_secret`) VALUES
  ('system.name','黔能碳溯','系统名称',0),
  ('system.version','0.1.0','当前版本',0),
  ('rule.anomaly.default_threshold','0.2','初审异常默认波动阈值(±20%)',0),
  ('hashchain.genesis','0000000000000000000000000000000000000000000000000000000000000000','哈希链创世块哈希',0);

-- ============================================================================
-- v1.1 增量（按更新后需求）：物流追踪 / 绿色金融 / 电子签章 / 大屏快照 /
--      供应链合同 / 外部API调用日志 / 公开验真日志；化验单支持多模态视觉识别
-- 说明：v1.0 共 38 张表，v1.1 新增 8 张，合计 46 张核心表。
-- ============================================================================

-- 39. 物流追踪表（车牌起终点 → 高德地图模拟轨迹 → 里程）
DROP TABLE IF EXISTS `ent_logistics_trip`;
CREATE TABLE `ent_logistics_trip` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `trip_no`         VARCHAR(64) NOT NULL COMMENT '运输单号',
  `org_id`          BIGINT UNSIGNED NOT NULL COMMENT '企业机构id',
  `sc_flow_id`      BIGINT UNSIGNED DEFAULT NULL COMMENT '关联供应链流转id(sc_material_flow)',
  `plate_no`        VARCHAR(16) DEFAULT NULL COMMENT '车牌号',
  `transport_mode`  VARCHAR(32) NOT NULL COMMENT '运输方式: 公路/铁路/水运',
  `start_name`      VARCHAR(128) DEFAULT NULL COMMENT '起点名称',
  `start_lng`       DECIMAL(11,7) DEFAULT NULL COMMENT '起点经度',
  `start_lat`       DECIMAL(10,7) DEFAULT NULL COMMENT '起点纬度',
  `end_name`        VARCHAR(128) DEFAULT NULL COMMENT '终点名称',
  `end_lng`         DECIMAL(11,7) DEFAULT NULL COMMENT '终点经度',
  `end_lat`         DECIMAL(10,7) DEFAULT NULL COMMENT '终点纬度',
  `route_json`      JSON DEFAULT NULL COMMENT '轨迹点数组(高德模拟轨迹/打开地图划线)',
  `mileage_km`      DECIMAL(12,3) DEFAULT NULL COMMENT '里程(km)',
  `status`          VARCHAR(16) NOT NULL DEFAULT 'IN_TRANSIT' COMMENT 'IN_TRANSIT运输中/ARRIVED已到达',
  `start_time`      DATETIME DEFAULT NULL COMMENT '发车时间',
  `arrive_time`     DATETIME DEFAULT NULL COMMENT '到达时间',
  `create_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`         TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_trip_no` (`trip_no`),
  KEY `idx_trip_org` (`org_id`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='物流追踪表';

-- 40. 绿色金融信誉档案表（信誉分 + 预授信额度，测度数据见公式 F7/F8）
DROP TABLE IF EXISTS `fin_credit_profile`;
CREATE TABLE `fin_credit_profile` (
  `id`                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `org_id`              BIGINT UNSIGNED NOT NULL COMMENT '企业机构id',
  `score`               DECIMAL(6,2) NOT NULL COMMENT '信誉分(0~100)',
  `level`               VARCHAR(8) NOT NULL COMMENT '信用等级: AAA/AA/A/B',
  `score_detail_json`   JSON DEFAULT NULL COMMENT '评分明细(完整性/及时性/稳定性/合规)',
  `base_quota`          DECIMAL(16,2) DEFAULT NULL COMMENT '基准额度(万元,按行业规模分档)',
  `credit_quota`        DECIMAL(16,2) DEFAULT NULL COMMENT '预授信额度(万元)',
  `history_count`       INT NOT NULL DEFAULT 0 COMMENT '历史核算任务数',
  `apply_count`         INT NOT NULL DEFAULT 0 COMMENT '历史申报(护照)数',
  `calc_time`           DATETIME DEFAULT NULL COMMENT '最近评分时间',
  `create_time`         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fin_org` (`org_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='绿色金融信誉档案表';

-- 41. 绿色金融授信申请表
DROP TABLE IF EXISTS `fin_credit_apply`;
CREATE TABLE `fin_credit_apply` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `apply_no`        VARCHAR(64) NOT NULL COMMENT '授信申请编号',
  `org_id`          BIGINT UNSIGNED NOT NULL COMMENT '企业机构id',
  `bank_name`       VARCHAR(128) DEFAULT NULL COMMENT '意向金融机构',
  `apply_quota`     DECIMAL(16,2) NOT NULL COMMENT '申请额度(万元)',
  `purpose`         VARCHAR(255) DEFAULT NULL COMMENT '资金用途(减排改造/供应链/经营周转)',
  `remark`          TEXT DEFAULT NULL COMMENT '备注',
  `status`          VARCHAR(16) NOT NULL DEFAULT 'SUBMITTED' COMMENT 'SUBMITTED已提交/APPROVING审批中/APPROVED通过/REJECTED驳回',
  `create_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`         TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fin_apply_no` (`apply_no`),
  KEY `idx_fin_apply_org` (`org_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='绿色金融授信申请表';

-- 42. 供应链合同表（供应商资质/合同附件，隶属供应链协同模块）
DROP TABLE IF EXISTS `sc_supplier_contract`;
CREATE TABLE `sc_supplier_contract` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `org_id`         BIGINT UNSIGNED NOT NULL COMMENT '企业机构id',
  `partner_id`     BIGINT UNSIGNED NOT NULL COMMENT '伙伴id(sc_supplier)',
  `contract_no`    VARCHAR(64) DEFAULT NULL COMMENT '合同编号',
  `contract_name`  VARCHAR(128) DEFAULT NULL COMMENT '合同名称',
  `contract_type`  VARCHAR(32) DEFAULT NULL COMMENT '合同类型: 采购/销售/长期协议',
  `amount`         DECIMAL(18,2) DEFAULT NULL COMMENT '合同金额(元)',
  `sign_date`      DATE DEFAULT NULL COMMENT '签订日期',
  `valid_to`       DATE DEFAULT NULL COMMENT '有效期至',
  `file_id`        BIGINT UNSIGNED DEFAULT NULL COMMENT '合同/资质附件id(sys_file)',
  `qualification_url` VARCHAR(255) DEFAULT NULL COMMENT '供应商资质文件地址',
  `status`         VARCHAR(16) NOT NULL DEFAULT 'VALID' COMMENT 'VALID有效/EXPIRED过期/TERMINATED终止',
  `create_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`        TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_sc_contract_org` (`org_id`,`partner_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='供应链合同表';

-- 43. 初审意见书表（电子签章：初审通过后印章图片叠加到审批单）
DROP TABLE IF EXISTS `gov_approval_letter`;
CREATE TABLE `gov_approval_letter` (
  `id`                 BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `letter_no`          VARCHAR(64) NOT NULL COMMENT '意见书编号',
  `application_id`     BIGINT UNSIGNED DEFAULT NULL COMMENT '护照申请id',
  `review_task_id`     BIGINT UNSIGNED DEFAULT NULL COMMENT '关联初审任务id(gov_review_task)',
  `org_id`             BIGINT UNSIGNED NOT NULL COMMENT '被审企业id',
  `content`            TEXT DEFAULT NULL COMMENT '意见书正文',
  `stamped_file_id`    BIGINT UNSIGNED DEFAULT NULL COMMENT '盖章后意见书文件id(sys_file)',
  `seal_url`           VARCHAR(255) DEFAULT NULL COMMENT '所用印章图片地址',
  `stamp_by`           BIGINT UNSIGNED DEFAULT NULL COMMENT '盖章人id',
  `stamp_time`         DATETIME DEFAULT NULL COMMENT '盖章时间',
  `hash_value`         CHAR(64) DEFAULT NULL COMMENT '盖章文件哈希(存证)',
  `create_time`        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_letter_no` (`letter_no`),
  KEY `idx_letter_app` (`application_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='初审意见书表(电子签章)';

-- 44. 大屏态势快照表（定时预聚合，大屏秒开）
DROP TABLE IF EXISTS `gov_summary_snapshot`;
CREATE TABLE `gov_summary_snapshot` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `snapshot_type` VARCHAR(32) NOT NULL COMMENT '快照类型: REGION_CITY省→市州/INDUSTRY行业/PRODUCT产品/TREND趋势',
  `period`       VARCHAR(16) DEFAULT NULL COMMENT '统计周期',
  `dim_key`      VARCHAR(64) NOT NULL COMMENT '维度键(市州/行业名)',
  `co2e_total`   DECIMAL(18,6) DEFAULT NULL COMMENT '排放总量(kgCO2e)',
  `org_count`    INT NOT NULL DEFAULT 0 COMMENT '企业数',
  `intensity_avg` DECIMAL(18,6) DEFAULT NULL COMMENT '平均碳强度',
  `extra_json`   JSON DEFAULT NULL COMMENT '附加指标',
  `snapshot_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '快照时间',
  PRIMARY KEY (`id`),
  KEY `idx_snap` (`snapshot_type`,`snapshot_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='大屏态势快照表';

-- 45. 外部 API 调用日志表（LLM/多模态/高德/OSS 调用留痕 + 成本统计）
DROP TABLE IF EXISTS `sys_api_invoke_log`;
CREATE TABLE `sys_api_invoke_log` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `api_type`     VARCHAR(32) NOT NULL COMMENT 'API类型: LLM/VISION/AMAP/OCR/OSS/SMS',
  `biz_type`     VARCHAR(32) DEFAULT NULL COMMENT '业务场景: AI_CHAT/LAB_RECOGNIZE/GEOCODE/CHECKIN_ADDR...',
  `org_id`       BIGINT UNSIGNED DEFAULT NULL COMMENT '机构id',
  `user_id`      BIGINT UNSIGNED DEFAULT NULL COMMENT '用户id',
  `request_summary` VARCHAR(500) DEFAULT NULL COMMENT '请求摘要(脱敏)',
  `success`      TINYINT NOT NULL DEFAULT 1 COMMENT '是否成功: 0否/1是',
  `cost_tokens`  INT DEFAULT NULL COMMENT '消耗token(LLM/多模态)',
  `duration_ms`  INT DEFAULT NULL COMMENT '耗时(毫秒)',
  `error_msg`    VARCHAR(500) DEFAULT NULL COMMENT '错误信息',
  `create_time`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '调用时间',
  PRIMARY KEY (`id`),
  KEY `idx_api_type` (`api_type`,`create_time`),
  KEY `idx_api_org` (`org_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='外部API调用日志表';

-- 46. 公开验真访问日志表（防扫描/审计）
DROP TABLE IF EXISTS `sys_verify_log`;
CREATE TABLE `sys_verify_log` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `passport_id`  BIGINT UNSIGNED DEFAULT NULL COMMENT '护照id',
  `passport_no`  VARCHAR(64) DEFAULT NULL COMMENT '护照编号',
  `verify_token` VARCHAR(64) NOT NULL COMMENT '验真令牌',
  `result`       VARCHAR(16) NOT NULL COMMENT '验真结果: PASS/FAIL',
  `ip`           VARCHAR(64) DEFAULT NULL COMMENT '访问IP',
  `user_agent`   VARCHAR(255) DEFAULT NULL COMMENT 'UA',
  `verify_time`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '验真时间',
  PRIMARY KEY (`id`),
  KEY `idx_verify_token` (`verify_token`,`verify_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='公开验真访问日志表';

-- ----------------------------------------------------------------------------
-- v1.1 化验单表增强：支持多模态视觉大模型识别（qwen-vl 等）
-- ----------------------------------------------------------------------------
ALTER TABLE `lab_report`
  ADD COLUMN `vision_engine`  VARCHAR(16) DEFAULT NULL COMMENT '视觉引擎: QWEN_VL/GPT4V/PADDLE_NONE' AFTER `ocr_engine`,
  ADD COLUMN `vision_model`   VARCHAR(64) DEFAULT NULL COMMENT '视觉模型名: qwen-vl-plus...' AFTER `vision_engine`,
  ADD COLUMN `vision_prompt`  VARCHAR(500) DEFAULT NULL COMMENT '读图提示词快照' AFTER `vision_model`,
  ADD COLUMN `raw_result_json` JSON DEFAULT NULL COMMENT '大模型原始返回' AFTER `ocr_result_json`;

-- ----------------------------------------------------------------------------
-- v1.1 初始字典补充
-- ----------------------------------------------------------------------------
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

-- ----------------------------------------------------------------------------
-- v1.2 企业端「整改计划生成与预算预估」模块（超级管理员端：全链路审计与存证中心配套）
-- ----------------------------------------------------------------------------
DROP TABLE IF EXISTS `ent_rectify_issue`;
CREATE TABLE `ent_rectify_issue` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `issue_no`      VARCHAR(64)  NOT NULL COMMENT '整改事项编号',
  `org_id`        BIGINT UNSIGNED NOT NULL COMMENT '企业id',
  `source_type`   VARCHAR(32)  NOT NULL COMMENT '来源: 初审退回/波动预警/核查退回',
  `topic`         VARCHAR(500) NOT NULL COMMENT '事项描述',
  `risk_level`    VARCHAR(8)   NOT NULL DEFAULT 'MEDIUM' COMMENT '风险: HIGH/MEDIUM/LOW',
  `status`        VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT '状态: PENDING待整改/RECTIFYING整改中/CLOSED已闭环',
  `plan_json`     JSON DEFAULT NULL COMMENT 'AI生成的整改措施清单(JSON数组)',
  `budget_json`   JSON DEFAULT NULL COMMENT '预算预估明细(JSON数组, 含10%预备费汇总)',
  `hash_chain_seq` BIGINT UNSIGNED DEFAULT NULL COMMENT '哈希链区块序号(存证)',
  `submit_time`   DATETIME DEFAULT NULL COMMENT '提交审批时间',
  `create_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`       TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_rectify_no` (`issue_no`),
  KEY `idx_rectify_org_status` (`org_id`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='企业整改事项表(整改计划生成与预算预估)';

DROP TABLE IF EXISTS `ent_rectify_budget`;
CREATE TABLE `ent_rectify_budget` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `issue_id`    BIGINT UNSIGNED NOT NULL COMMENT '整改事项id',
  `cat`         VARCHAR(64)  NOT NULL COMMENT '费用科目: 设备改造/检测费/培训费/第三方服务',
  `basis`       VARCHAR(255) DEFAULT NULL COMMENT '预算依据(数量×单价说明)',
  `qty`         DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '数量',
  `unit`        VARCHAR(16)  DEFAULT NULL COMMENT '单位: 项/点位/人天/批次',
  `price`       DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '单价(元)',
  `amount`      DECIMAL(14,2) NOT NULL DEFAULT 0 COMMENT '小计(元)',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_rectify_budget_issue` (`issue_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='整改预算明细表';

-- 整改事项演示数据
INSERT INTO `ent_rectify_issue` (`issue_no`,`org_id`,`source_type`,`topic`,`risk_level`,`status`) VALUES
  ('ZG-2026-041', 1001, '初审退回', '上月原煤消耗台账缺磅单佐证，数据完整性不足', 'HIGH', 'PENDING'),
  ('ZG-2026-039', 1001, '波动预警', '范围二购电排放环比 +27.4%，超出 ±20% 阈值', 'HIGH', 'PENDING'),
  ('ZG-2026-035', 1001, '核查退回', '运输因子选用与 CBAM 口径不一致，需补充里程证据链', 'MEDIUM', 'RECTIFYING'),
  ('ZG-2026-030', 1002, '波动预警', '化验单发热量字段缺失 2 批次，影响 F2 核算参数', 'MEDIUM', 'CLOSED');
-- ----------------------------------------------------------------------------
-- v1.3 国家级审批部门（终审发证 / 跨国互认 / 黑名单 / 国际关税预警）4 张核心表
-- ----------------------------------------------------------------------------
DROP TABLE IF EXISTS `nat_final_issue`;
CREATE TABLE `nat_final_issue` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `application_no`  VARCHAR(64)  NOT NULL COMMENT '申请单号（关联 passport_application.no）',
  `passport_no`     VARCHAR(64)  DEFAULT NULL COMMENT '护照编号（终审通过签发后生成）',
  `org_id`          BIGINT UNSIGNED DEFAULT NULL COMMENT '企业 id',
  `ent_name`        VARCHAR(200) DEFAULT NULL COMMENT '企业名称',
  `period`          VARCHAR(32)  DEFAULT NULL COMMENT '核算期',
  `product_name`    VARCHAR(200) DEFAULT NULL COMMENT '产品 / 声明单位',
  `agency_conclusion` VARCHAR(16) DEFAULT NULL COMMENT '核查机构复核结论：PASSED / REJECTED',
  `status`          VARCHAR(16)  NOT NULL DEFAULT 'PENDING' COMMENT '终审状态：PENDING / APPROVED / REJECTED',
  `total_co2e`      DECIMAL(18,4) DEFAULT NULL COMMENT '碳足迹总量 tCO2e',
  `intensity`       DECIMAL(18,6) DEFAULT NULL COMMENT '产品碳强度 tCO2e/t',
  `hash_chain_seq`  BIGINT UNSIGNED DEFAULT NULL COMMENT 'F10 哈希链区块号（防篡改存证）',
  `verify_token`    VARCHAR(64)  DEFAULT NULL COMMENT 'F11 防伪验证令牌（二维码内容）',
  `signer_name`     VARCHAR(100) DEFAULT NULL COMMENT '签发人（国家级终审专员）',
  `issue_time`      DATETIME DEFAULT NULL COMMENT '签发时间',
  `create_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`         TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_nat_issue_app` (`application_no`),
  KEY `idx_nat_issue_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='国家级终审与发证记录表';

DROP TABLE IF EXISTS `nat_mutual_scan`;
CREATE TABLE `nat_mutual_scan` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `passport_no`   VARCHAR(64)  NOT NULL COMMENT '护照编号',
  `country`       VARCHAR(64)  NOT NULL COMMENT '查验国家 / 地区',
  `city`          VARCHAR(80)  DEFAULT NULL COMMENT '查验城市',
  `ip`            VARCHAR(64)  DEFAULT NULL COMMENT '来源 IP',
  `verify_result` VARCHAR(16)  NOT NULL DEFAULT 'VERIFIED' COMMENT '查验结果：VERIFIED / DISCREPANCY',
  `scan_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '扫码时间',
  `deleted`       TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_nat_scan_time` (`scan_time`),
  KEY `idx_nat_scan_country` (`country`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='跨国互认扫码查验记录表';

DROP TABLE IF EXISTS `nat_blacklist`;
CREATE TABLE `nat_blacklist` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `ent_name`       VARCHAR(200) NOT NULL COMMENT '违规企业名称',
  `org_id`         BIGINT UNSIGNED DEFAULT NULL COMMENT '企业 id',
  `reason`         VARCHAR(500) NOT NULL COMMENT '违规原因',
  `severity`       VARCHAR(8)   NOT NULL DEFAULT 'MEDIUM' COMMENT '严重级别：HIGH / MEDIUM',
  `penalty_status` VARCHAR(16)  NOT NULL DEFAULT 'NOTIFIED' COMMENT '处置状态：FROZEN 已冻结 / NOTIFIED 已通报 / OBSERVING 观察中',
  `source`         VARCHAR(32)  DEFAULT NULL COMMENT '证据来源：数据核查 / 海关协查 / 匿名举报',
  `evidence_no`    VARCHAR(64)  DEFAULT NULL COMMENT '证据编号',
  `create_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`        TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_nat_black_status` (`penalty_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='国家级黑名单通报系统表';

DROP TABLE IF EXISTS `nat_tariff_rule`;
CREATE TABLE `nat_tariff_rule` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `industry`       VARCHAR(64)  NOT NULL COMMENT '行业：钢铁 / 铝 / 水泥 / 化肥 / 电力 / 氢',
  `product_scope`  VARCHAR(255) DEFAULT NULL COMMENT '产品范围描述（CN 编码）',
  `tariff_rate`    DECIMAL(12,4) NOT NULL COMMENT 'CBAM 碳关税税率（EUR/tCO2e）',
  `free_allowance` DECIMAL(5,2)  NOT NULL DEFAULT 0 COMMENT '免费配额比例（%）',
  `effective_from` DATE NOT NULL COMMENT '生效日期',
  `note`           VARCHAR(255) DEFAULT NULL COMMENT '影响测算口径说明',
  `status`         VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / FROZEN',
  `create_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`        TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_nat_tariff_industry` (`industry`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='国际关税预警规则表（CBAM）';

-- 国际关税预警演示数据（CBAM 基准规则）
INSERT INTO `nat_tariff_rule` (`industry`,`product_scope`,`tariff_rate`,`free_allowance`,`effective_from`,`note`,`status`) VALUES
  ('钢铁','粗钢、钢材轧制产品（CN 72）', 87.27, 97.50, '2026-01-01', '2034 年免费配额逐年退坡至 0', 'ACTIVE'),
  ('铝','原铝及铝制品（CN 76）', 87.27, 97.50, '2026-01-01', '直接排放纳入，间接排放暂缓', 'ACTIVE'),
  ('水泥','水泥熟料及水泥（CN 2523）', 87.27, 97.50, '2026-01-01', '2026 年全面执行，豁免叠加电耗核算', 'ACTIVE'),
  ('化肥','氮肥及部分磷肥（CN 31）', 87.27, 96.00, '2026-01-01', '出口体量较小但单位排放高', 'ACTIVE'),
  ('电力','并网直购电力（间接排放）', 87.27, 0.00, '2026-01-01', '欧洲购电协议 PPA 可抵扣', 'ACTIVE'),
  ('氢','灰氢与部分蓝氢（CN 2804）', 70.90, 95.00, '2026-01-01', '绿氢占比逐年提升', 'ACTIVE');

-- 跨国互认查验演示数据
INSERT INTO `nat_mutual_scan` (`passport_no`,`country`,`city`,`ip`,`verify_result`,`scan_time`) VALUES
  ('QN-PP-2026-0041','德国','汉堡','91.66.8.120','VERIFIED','2026-11-25 14:23:08'),
  ('QN-PP-2026-0038','法国','马赛','176.148.21.90','VERIFIED','2026-11-25 11:02:44'),
  ('QN-PP-2026-0021','荷兰','鹿特丹','80.112.3.77','DISCREPANCY','2026-11-24 22:41:19'),
  ('QN-PP-2026-0055','比利时','安特卫普','81.246.18.12','VERIFIED','2026-11-24 09:16:30'),
  ('QN-PP-2026-0033','德国','杜伊斯堡','91.65.44.201','VERIFIED','2026-11-23 18:37:55'),
  ('QN-PP-2026-0048','意大利','热那亚','93.66.102.35','VERIFIED','2026-11-23 08:12:03');

-- 国家级终审待办演示数据（核查机构已复核通过 → 待终审）
INSERT INTO `nat_final_issue` (`application_no`,`org_id`,`ent_name`,`period`,`product_name`,`agency_conclusion`,`status`,`total_co2e`,`intensity`) VALUES
  ('SQ-2026-0041', 1001, '贵州黔能矿业有限责任公司', '2026-Q3', '精煤（洗选产品）', 'PASSED', 'PENDING', 3842.7500, 0.184200),
  ('SQ-2026-0038', 1002, '贵州中伟新能源材料有限公司', '2026-09', '磷酸铁锂正极材料', 'PASSED', 'PENDING', 1286.4000, 1.208000),
  ('SQ-2026-0045', 1003, '贵州磷化集团有限责任公司', '2026-09', '磷酸二铵', 'REJECTED', 'PENDING', 7640.2000, 0.940000);

-- 黑名单演示数据
INSERT INTO `nat_blacklist` (`ent_name`,`org_id`,`reason`,`severity`,`penalty_status`,`source`,`evidence_no`) VALUES
  ('贵州某焦化有限公司', 1009, '核算边界造假：原料煤耗重复计入、运输因子选用不当', 'HIGH', 'FROZEN', '海关协查', 'EV-2026-0917'),
  ('黔中某铝业有限公司', 1012, '化验单热值字段与原始记录不一致（疑似篡改）', 'HIGH', 'NOTIFIED', '数据核查', 'EV-2026-0871'),
  ('某磷化工企业', 1015, '第三方核查期内提供不完整运行台账', 'MEDIUM', 'OBSERVING', '匿名举报', 'EV-2026-0755');-- ============================================================================
-- 十、演示数据扩充（v1.4）：机构/用户/字典/企业/产品/核算/出口合规/物流/金融
-- 说明：
--   1) 与既有角色种子 sys_role(1~7) 对接，用户角色绑定见 sys_user_role。
--   2) org_id 约定：1=省厅、11~19=市州局、2/3=核查机构、999=国家级终审中心、
--      1001~1015=企业（含 1009/1012/1015 黑名单企业）。
--   3) 出口方向覆盖：欧盟(德/法/荷/比/意)、美国、德国、韩国、东南亚、中东、澳洲，
--      对应数据包 data_package、碳护照 carbon_passport、物流 ent_logistics_trip、
--      跨国查验 nat_mutual_scan 四类出海证据链。
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 10.1 机构：平台/省厅/市州局/核查机构/国家级中心/企业
-- ----------------------------------------------------------------------------
INSERT INTO `sys_org` (`id`,`org_type`,`name`,`short_name`,`org_code`,`parent_id`,`province`,`city`,`district`,`address`,`industry_code`,`industry_type`,`legal_person`,`contact_name`,`contact_phone`,`credit_rating`,`status`) VALUES
  (1,'GOV','贵州省生态环境厅','省生态环境厅','GOV5200000000000001',0,'贵州省','贵阳市','观山湖区','贵阳市观山湖区林城东路 100 号',NULL,'省厅监管','李厅长','李处长','0851-85500001','AAA','ENABLED'),
  (11,'GOV','贵阳市生态环境局','贵阳局','GOV5201000000000011',1,'贵州省','贵阳市','观山湖区','贵阳市观山湖区会展东路 8 号',NULL,'省厅监管','刘局长','刘科长','0851-85501011','AAA','ENABLED'),
  (12,'GOV','六盘水市生态环境局','六盘水局','GOV5202000000000012',1,'贵州省','六盘水市','钟山区','六盘水市钟山区凉都大道中段',NULL,'省厅监管','吴局长','吴科长','0858-85502012','AAA','ENABLED'),
  (13,'GOV','遵义市生态环境局','遵义局','GOV5203000000000013',1,'贵州省','遵义市','汇川区','遵义市汇川区厦门路 10 号',NULL,'省厅监管','杨局长','杨科长','0851-85503013','AAA','ENABLED'),
  (14,'GOV','安顺市生态环境局','安顺局','GOV5204000000000014',1,'贵州省','安顺市','西秀区','安顺市西秀区中华东路 66 号',NULL,'省厅监管','陈局长','陈科长','0851-85504014','AAA','ENABLED'),
  (15,'GOV','毕节市生态环境局','毕节局','GOV5205000000000015',1,'贵州省','毕节市','七星关区','毕节市七星关区滨河东路 5 号',NULL,'省厅监管','罗局长','罗科长','0857-85505015','AAA','ENABLED'),
  (16,'GOV','铜仁市生态环境局','铜仁局','GOV5206000000000016',1,'贵州省','铜仁市','碧江区','铜仁市碧江区锦江北路 22 号',NULL,'省厅监管','姚局长','姚科长','0856-85506016','AAA','ENABLED'),
  (17,'GOV','黔东南州生态环境局','黔东南局','GOV5226000000000017',1,'贵州省','黔东南州','凯里市','凯里市北京东路 11 号',NULL,'省厅监管','龙局长','龙科长','0855-85507017','AAA','ENABLED'),
  (18,'GOV','黔南州生态环境局','黔南局','GOV5227000000000018',1,'贵州省','黔南州','都匀市','都匀市剑江中路 88 号',NULL,'省厅监管','潘局长','潘科长','0854-85508018','AAA','ENABLED'),
  (19,'GOV','黔西南州生态环境局','黔西南局','GOV5223000000000019',1,'贵州省','黔西南州','兴义市','兴义市桔山大道中段',NULL,'省厅监管','黄局长','黄科长','0859-85509019','AAA','ENABLED'),
  (2,'AGENCY','中环低碳国际核查中心','中环核查','AGY5200000000000002',0,'贵州省','贵阳市','南明区','贵阳市南明区遵义路 1 号',NULL,'国际核查','陈文博','陈主任','0851-85500002','AAA','ENABLED'),
  (3,'AGENCY','贵州方圆国际认证有限公司','方圆认证','AGY5200000000000003',0,'贵州省','贵阳市','云岩区','贵阳市云岩区延安中路 60 号',NULL,'国际核查','方远','方圆主任','0851-85500003','AA','ENABLED'),
  (999,'GOV','国家应对气候变化战略研究中心','国家气候中心','GOV1100000000000999',0,'北京市','北京市','西城区','北京市西城区三里河路 46 号',NULL,'国家级终审','周司长','周司长','010-85509999','AAA','ENABLED'),
  (1001,'ENTERPRISE','贵州黔能矿业有限责任公司','黔能矿业','91520200MA00000001',12,'贵州省','六盘水市','盘州市','六盘水市盘州市红果经济开发区', 'B0610','煤炭开采和洗选业','王建民','王总','13885110001','AAA','ENABLED'),
  (1002,'ENTERPRISE','贵州中伟新能源材料有限公司','中伟新材','91520600MA00000002',16,'贵州省','铜仁市','大龙开发区','铜仁市大龙经济开发区新能源大道 1 号','C3985','新能源材料制造','陈伟达','赵厂','13985110002','AAA','ENABLED'),
  (1003,'ENTERPRISE','贵州磷化集团有限责任公司','磷化集团','91520100MA00000003',11,'贵州省','贵阳市','南明区','贵阳市南明区中华南路 36 号','C2621','磷肥制造','李建国','何经理','13885110003','AAA','ENABLED'),
  (1004,'ENTERPRISE','贵州广铝铝业有限公司','广铝铝业','91520181MA00000004',11,'贵州省','贵阳市','清镇市','贵阳市清镇市站街镇铝工业园','C3216','铝冶炼','周强','周厂长','13885110004','AAA','ENABLED'),
  (1005,'ENTERPRISE','首钢贵阳特殊钢有限责任公司','贵阳特钢','91520123MA00000005',11,'贵州省','贵阳市','修文县','贵阳市修文县扎佐镇钢铁大道','C3140','钢压延加工','宋铁山','宋经理','13885110005','AA','ENABLED'),
  (1006,'ENTERPRISE','贵州水城水泥股份有限公司','水城水泥','91520221MA00000006',12,'贵州省','六盘水市','水城区','六盘水市水城区双水工业园','C3011','水泥制造','石坚','石经理','13885110006','AA','ENABLED'),
  (1007,'ENTERPRISE','贵州盘江电力股份有限公司','盘江电力','91520281MA00000007',12,'贵州省','六盘水市','盘州市','六盘水市盘州市洒基镇电厂路 1 号','D4411','火力发电','黎明电','黎总','13885110007','AA','ENABLED'),
  (1008,'ENTERPRISE','贵州新氢能科技有限公司','新氢科技','91520500MA00000008',15,'贵州省','毕节市','织金县','毕节市织金县经济开发区氢能大道','C2629','化工新材料','黄氢','黄经理','13885110008','A','ENABLED'),
  (1009,'ENTERPRISE','贵州某焦化有限公司','某焦化公司','91520200MA00000009',12,'贵州省','六盘水市','盘州市','六盘水市盘州市鸡场坪乡焦化园','C2521','焦炭制造','焦某','焦经办','13885110009','B','DISABLED'),
  (1010,'ENTERPRISE','贵州振华新材料股份有限公司','振华新材','91520113MA00000010',11,'贵州省','贵阳市','白云区','贵阳市白云区沙文生态科技园','C3985','新能源材料制造','郑华','郑经理','13885110010','AA','ENABLED'),
  (1011,'ENTERPRISE','遵义铝业股份有限公司','遵义铝业','91520321MA00000011',13,'贵州省','遵义市','播州区','遵义市播州区南白镇铝业园','C3216','铝冶炼','遵铝','遵经理','13885110011','AA','ENABLED'),
  (1012,'ENTERPRISE','黔中某铝业有限公司','黔中铝业','91520400MA00000012',14,'贵州省','安顺市','平坝区','安顺市平坝区夏云工业园','C3216','铝冶炼','铝某','铝经办','13885110012','A','DISABLED'),
  (1013,'ENTERPRISE','贵州开磷化肥有限公司','开磷化肥','91520121MA00000013',11,'贵州省','贵阳市','开阳县','贵阳市开阳县城关镇磷都大道','C2621','磷肥制造','开磷','开经理','13885110013','AA','ENABLED'),
  (1014,'ENTERPRISE','贵州盘江精煤股份有限公司','盘江精煤','91520200MA00000014',12,'贵州省','六盘水市','盘州市','六盘水市盘州市干沟桥精煤基地','B0610','煤炭开采和洗选业','精煤山','精经理','13885110014','AAA','ENABLED'),
  (1015,'ENTERPRISE','贵州某磷化工企业','某磷化工','91522700MA00000015',18,'贵州省','黔南州','瓮安县','黔南州瓮安县银盏工业园区','C2622','磷化学工业','磷某','磷经办','13885110015','A','ENABLED');
-- ----------------------------------------------------------------------------
-- 10.2 用户与角色绑定（口令列为演示占位，正式环境统一替换为 BCrypt 哈希）
-- ----------------------------------------------------------------------------
INSERT INTO `sys_user` (`id`,`org_id`,`username`,`password`,`real_name`,`phone`,`email`,`user_type`,`position`,`status`,`last_login_time`,`last_login_ip`) VALUES
  (1,0,'superadmin','$2a$10$HrZ9Y5c4EFts9yHaUO7S6e6OLEk/IX62IkAFph/hGtYSYtZOWGqe.','系统管理员','18885000001','superadmin@qnct.example.gov.cn','ADMIN','平台运维主管','ENABLED','2026-11-27 08:30:00','127.0.0.1'),
  (2,1,'gov','$2a$10$za79rLBsO11sucFZd.kwS.IyRpbepf9cQcly.WZIRhNjdfrfdPBmq','李处长','18885000002','gov@qnct.example.gov.cn','GOV','省厅审核处处长','ENABLED','2026-11-27 09:05:00','202.75.211.10'),
  (3,2,'agency','$2a$10$demo.bcrypt.hash.agency','陈主任','18885000003','agency@qnct.example.gov.cn','AGENCY','国际核查中心主任','ENABLED','2026-11-27 09:12:00','202.75.211.21'),
  (4,1001,'enterprise','$2a$10$demo.bcrypt.hash.ent','王总','18885000004','wangzong@qncoalmine.cn','ENTERPRISE','企业总经理','ENABLED','2026-11-27 09:20:00','222.86.10.88'),
  (5,1,'gov2','$2a$10$za79rLBsO11sucFZd.kwS.IyRpbepf9cQcly.WZIRhNjdfrfdPBmq2','张副处','18885000005','zhangfu@qnct.example.gov.cn','GOV','省厅初审专员','ENABLED','2026-11-27 09:25:00','202.75.211.11'),
  (6,1002,'ent2','$2a$10$demo.bcrypt.hash.ent2','赵厂','18885000006','zhaochang@zhongwei.com','ENTERPRISE','能碳管理厂长','ENABLED','2026-11-27 09:31:00','222.86.10.90'),
  (7,999,'national','$2a$10$demo.bcrypt.hash.national','周司长','18885000007','zhou@ncecc.gov.cn','GOV','国家级终审专员','ENABLED','2026-11-27 09:40:00','123.126.10.5'),
  (8,1003,'ent3','$2a$10$demo.bcrypt.hash.ent3','何经理','18885000008','hejingli@phosphorus.cn','ENTERPRISE','生产运行经理','ENABLED','2026-11-26 16:00:00','222.86.10.91'),
  (9,1004,'ent4','$2a$10$demo.bcrypt.hash.ent4','周厂长','18885000009','zhouchang@guanglv.cn','ENTERPRISE','电解铝厂长','ENABLED','2026-11-26 15:40:00','222.86.10.92'),
  (10,1005,'ent5','$2a$10$demo.bcrypt.hash.ent5','宋经理','18885000010','songjingli@guiyangsteel.cn','ENTERPRISE','安全环保经理','ENABLED','2026-11-26 15:20:00','222.86.10.93'),
  (11,1006,'ent6','$2a$10$demo.bcrypt.hash.ent6','石经理','18885000011','shijingli@shuichengcement.cn','ENTERPRISE','设备能源经理','ENABLED','2026-11-26 11:50:00','222.86.10.94'),
  (12,1007,'ent7','$2a$10$demo.bcrypt.hash.ent7','黎总','18885000012','lizong@panjiangpower.cn','ENTERPRISE','总经理','ENABLED','2026-11-26 10:30:00','222.86.10.95'),
  (13,1008,'ent8','$2a$10$demo.bcrypt.hash.ent8','黄经理','18885000013','huangjingli@xinhydrogen.cn','ENTERPRISE','氢能项目经理','ENABLED','2026-11-26 09:10:00','222.86.10.96'),
  (14,1010,'ent9','$2a$10$demo.bcrypt.hash.ent9','郑经理','18885000014','zhengjingli@zhenhuamaterial.cn','ENTERPRISE','研发总监','ENABLED','2026-11-25 17:40:00','222.86.10.97'),
  (15,1011,'ent10','$2a$10$demo.bcrypt.hash.ent10','遵经理','18885000015','zunjingli@zunyial.cn','ENTERPRISE','厂长','ENABLED','2026-11-25 16:20:00','222.86.10.98'),
  (16,1013,'ent11','$2a$10$demo.bcrypt.hash.ent11','开经理','18885000016','kaijingli@kailinfertilizer.cn','ENTERPRISE','经营经理','ENABLED','2026-11-25 15:00:00','222.86.10.99'),
  (17,1014,'ent12','$2a$10$demo.bcrypt.hash.ent12','精经理','18885000017','jingjingli@panjiangcleancoal.cn','ENTERPRISE','洗选厂长','ENABLED','2026-11-25 14:10:00','222.86.10.100'),
  (18,11,'gov3','$2a$10$za79rLBsO11sucFZd.kwS.IyRpbepf9cQcly.WZIRhNjdfrfdPBmq3','刘科长','18885000018','liuke@qnct.example.gov.cn','GOV','贵阳市局执法员','ENABLED','2026-11-25 11:00:00','202.75.211.12');

INSERT INTO `sys_user_role` (`user_id`,`role_id`) VALUES
  (1,1),(2,2),(3,5),(4,6),(5,3),(6,6),(7,2),
  (8,6),(9,6),(10,6),(11,6),(12,6),(13,6),(14,6),(15,6),(16,6),(17,6),(18,4);

-- ----------------------------------------------------------------------------
-- 10.3 数据字典类型与字典项（供字典中心 / 企业填报下拉使用）
-- ----------------------------------------------------------------------------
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
-- ----------------------------------------------------------------------------
-- 10.4 企业产品（碳足迹核算对象）
-- ----------------------------------------------------------------------------
INSERT INTO `ent_product` (`id`,`org_id`,`product_code`,`product_name`,`product_category`,`function_unit`,`annual_output`,`production_line`,`status`) VALUES
  (2001,1001,'PR-1001-01','原煤','原煤','1t',1200000,'盘州一矿采掘工作面','ENABLED'),
  (2002,1001,'PR-1001-02','精煤（洗选产品）','精煤（洗选产品）','1t',860000,'红果洗选厂一号线','ENABLED'),
  (2003,1002,'PR-1002-01','磷酸铁锂正极材料','磷酸铁锂正极材料','1t',48000,'前驱体反应车间 D 线','ENABLED'),
  (2004,1002,'PR-1002-02','三元前驱体（NCM622）','三元前驱体','1t',26000,'前驱体反应车间 E 线','ENABLED'),
  (2005,1003,'PR-1003-01','磷酸二铵（DAP）','磷酸二铵','1t',820000,'磷铵厂 2 号装置','ENABLED'),
  (2006,1003,'PR-1003-02','饲料级磷酸氢钙','磷酸二铵','1t',210000,'氢钙车间','ENABLED'),
  (2007,1004,'PR-1004-01','原铝锭','原铝锭','1t',310000,'电解一车间 288 槽','ENABLED'),
  (2008,1005,'PR-1005-01','优特钢棒材','优特钢棒材','1t',150000,'轧钢棒材线','ENABLED'),
  (2009,1006,'PR-1006-01','P.O 42.5 水泥','水泥','1t',1800000,'二号回转窑熟料线','ENABLED'),
  (2010,1007,'PR-1007-01','并网火电上网电量','上网电量','1万kWh',520000,'3 号 600MW 超临界机组','ENABLED'),
  (2011,1008,'PR-1008-01','高纯灰氢','灰氢','1t',18000,'煤气化制氢装置','ENABLED'),
  (2012,1009,'PR-1009-01','焦炭','焦炭','1t',420000,'焦炉 1 号','DISABLED'),
  (2013,1010,'PR-1010-01','三元前驱体（NCM811）','三元前驱体','1t',32000,'前驱体车间 A 线','ENABLED'),
  (2014,1010,'PR-1010-02','钴酸锂正极材料','钴酸锂正极材料','1t',9000,'正极材料车间 B 线','ENABLED'),
  (2015,1011,'PR-1011-01','原铝锭','原铝锭','1t',260000,'电解二车间 220 槽','ENABLED'),
  (2016,1012,'PR-1012-01','原铝锭','原铝锭','1t',90000,'电解车间小槽','DISABLED'),
  (2017,1013,'PR-1013-01','磷酸一铵（MAP）','磷酸一铵','1t',360000,'磷铵厂 1 号装置','ENABLED'),
  (2018,1014,'PR-1014-01','精煤（洗选产品）','精煤（洗选产品）','1t',980000,'干沟桥洗选厂','ENABLED'),
  (2019,1015,'PR-1015-01','磷酸氢钙','磷酸二铵','1t',120000,'磷化工车间','ENABLED');

-- ----------------------------------------------------------------------------
-- 10.5 工序/设施（核算边界内的主要排放源）
-- ----------------------------------------------------------------------------
INSERT INTO `ent_facility` (`id`,`org_id`,`product_id`,`facility_code`,`facility_name`,`facility_type`,`energy_type`,`capacity`,`location`,`status`) VALUES
  (2101,1001,2001,'FC-1001-01','采掘工作面','能源使用','电力',360,'盘州一矿 1202 采面','ENABLED'),
  (2102,1001,2001,'FC-1001-02','井下运输系统','能源使用','电力',220,'盘州一矿主斜井','ENABLED'),
  (2103,1001,2002,'FC-1001-03','洗选车间','能源使用','电力',480,'红果洗选厂','ENABLED'),
  (2104,1001,2002,'FC-1001-04','干燥窑','能源使用','原煤',60,'红果洗选厂烘干段','ENABLED'),
  (2105,1002,2003,'FC-1002-01','前驱体反应釜','工艺排放','电力',42,'前驱体车间 D 线','ENABLED'),
  (2106,1002,2003,'FC-1002-02','隧道烧结窑','能源使用','天然气',380,'烧结车间 2 号窑','ENABLED'),
  (2107,1002,2004,'FC-1002-03','共沉淀反应釜','工艺排放','电力',36,'前驱体车间 E 线','ENABLED'),
  (2108,1003,2005,'FC-1003-01','磷酸萃取装置','工艺排放','电力',520,'磷铵厂萃取段','ENABLED'),
  (2109,1003,2005,'FC-1003-02','氨化造粒干燥机','能源使用','原煤',180,'磷铵厂造粒段','ENABLED'),
  (2110,1003,2005,'FC-1003-03','尾气洗涤净化','工艺排放','电力',90,'磷铵厂尾气塔','ENABLED'),
  (2111,1004,2007,'FC-1004-01','300kA 电解槽','工艺排放','电力',288,'电解一车间','ENABLED'),
  (2112,1004,2007,'FC-1004-02','阳极组装车间','能源使用','天然气',40,'阳极车间','ENABLED'),
  (2113,1005,2008,'FC-1005-01','超高功率电弧炉','能源使用','电力',85,'炼钢车间 1 号炉','ENABLED'),
  (2114,1005,2008,'FC-1005-02','连轧机组','能源使用','天然气',120,'轧钢棒材线','ENABLED'),
  (2115,1006,2009,'FC-1006-01','回转窑(熟料烧成)','工艺排放','原煤',5000,'二号回转窑','ENABLED'),
  (2116,1006,2009,'FC-1006-02','生料磨机组','能源使用','电力',3000,'生料制备工段','ENABLED'),
  (2117,1007,2010,'FC-1007-01','600MW 汽轮发电机组','能源使用','原煤',600,'3 号机组','ENABLED'),
  (2118,1008,2011,'FC-1008-01','煤气化炉','工艺排放','原煤',120,'气化装置','ENABLED'),
  (2119,1008,2011,'FC-1008-02','PSA 变压吸附','能源使用','电力',60,'提纯装置','ENABLED'),
  (2120,1010,2013,'FC-1010-01','前驱体合成釜','工艺排放','电力',38,'A 线合成段','ENABLED'),
  (2121,1010,2014,'FC-1010-02','正极材料煅烧窑','能源使用','天然气',200,'B 线煅烧段','ENABLED'),
  (2122,1011,2015,'FC-1011-01','240kA 电解槽','工艺排放','电力',220,'电解二车间','ENABLED'),
  (2123,1013,2017,'FC-1013-01','磷酸一铵反应浓缩','工艺排放','原煤',260,'磷铵厂 1 号装置','ENABLED'),
  (2124,1014,2018,'FC-1014-01','重介洗选车间','能源使用','电力',520,'干沟桥洗选厂','ENABLED');

-- ----------------------------------------------------------------------------
-- 10.6 排放因子库（平台统一下发，含出海 CBAM 口径）
-- ----------------------------------------------------------------------------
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
  (6016,'EF-AIR-2026','航空货运','TRANSPORT',0.602000,'kgCO2e/t·km','3','V1.0','ICAO',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:19:00'),
  (6017,'EF-NCM-LFP-2026','磷酸铁锂前驱体合成侧因子','MATERIAL',360.000000,'kgCO2e/t','3','V1.0','企业实测(中伟)',1002,'ENTERPRISE','2026-01-01',NULL,'EFFECTIVE',2,'2026-02-01 09:00:00'),
  (6018,'EF-NCM-PREC-2026','三元前驱体镍钴资源隐含碳','MATERIAL',620.000000,'kgCO2e/t','3','V1.0','企业实测(振华)',1010,'ENTERPRISE','2026-01-01',NULL,'EFFECTIVE',2,'2026-02-01 09:10:00');
-- 因子年度/地域口径（Quick Win：区分全国 / 贵州 / 区域电网 / CBAM 默认）
UPDATE `emission_factor` SET `factor_year`=2022, `geo_scope`='NATIONAL' WHERE `id`=6001;
UPDATE `emission_factor` SET `factor_year`=2026, `geo_scope`='NATIONAL' WHERE `id` BETWEEN 6002 AND 6016;
UPDATE `emission_factor` SET `factor_year`=2026, `geo_scope`='PROVINCE_GZ' WHERE `id` BETWEEN 6017 AND 6018;
-- 贵州省电网因子（与全国因子分列，避免用全国值冒充省级口径）
INSERT INTO `emission_factor` (`id`,`factor_code`,`factor_name`,`category`,`factor_value`,`unit`,`scope`,`factor_year`,`geo_scope`,`version`,`source_org`,`owner_org_id`,`data_scope`,`valid_from`,`valid_to`,`status`,`audit_by`,`audit_time`) VALUES
  (6019,'EF-ELEC-GZ-2026','贵州省电网平均供电排放因子（2025 实测）','ENERGY',5703.000000,'kgCO2e/万kWh','2',2025,'PROVINCE_GZ','V1.0','贵州省生态环境厅',NULL,'PLATFORM','2026-01-01',NULL,'EFFECTIVE',2,'2026-01-10 10:00:00');
-- ----------------------------------------------------------------------------
-- 10.7 碳活动数据（2026-09 / 2026-10 / 2026-11，范围一/二/三）
-- ----------------------------------------------------------------------------
INSERT INTO `ent_activity_data` (`id`,`org_id`,`product_id`,`facility_id`,`period_type`,`period`,`activity_type`,`activity_name`,`quantity`,`unit`,`data_source`,`source_ref`,`factor_id`,`factor_value`,`gwp`,`emission_co2e`,`scope`,`data_status`,`submit_time`,`create_by`) VALUES
  (3001,1001,2002,2103,'MONTH','2026-09','ENERGY','电力（外购）',826.400000,'万kWh','METER','MTR-1001-202609-01',6001,5703.000000,1,4712959.200,'2','CONFIRMED',NULL,4),
  (3002,1001,2002,2104,'MONTH','2026-09','ENERGY','原煤',1244.000000,'t','MANUAL','BD-1001-202609-02',6002,1930.000000,1,2400920.000,'1','CONFIRMED',NULL,4),
  (3003,1001,2002,NULL,'MONTH','2026-09','ENERGY','柴油',34.500000,'t','MANUAL','BD-1001-202609-03',6003,3160.000000,1,109020.000,'1','CONFIRMED',NULL,4),
  (3004,1001,2002,NULL,'MONTH','2026-09','TRANSPORT','公路运输',55600.000000,'t·km','SUPPLY','SC-1001-202609-01',6013,0.078000,1,4336.800,'3','CONFIRMED',NULL,4),
  (3005,1001,2001,2101,'MONTH','2026-10','ENERGY','电力（外购）',842.600000,'万kWh','METER','MTR-1001-202610-01',6001,5703.000000,1,4805347.800,'2','CONFIRMED',NULL,4),
  (3006,1001,2002,2103,'MONTH','2026-10','ENERGY','电力（外购）',598.200000,'万kWh','METER','MTR-1001-202610-02',6001,5703.000000,1,3411534.600,'2','CONFIRMED',NULL,4),
  (3007,1001,2002,2104,'MONTH','2026-10','ENERGY','原煤',1280.500000,'t','MANUAL','BD-1001-202610-03',6002,1930.000000,1,2471365.000,'1','CONFIRMED',NULL,4),
  (3008,1001,2002,NULL,'MONTH','2026-10','ENERGY','柴油',36.200000,'t','MANUAL','BD-1001-202610-04',6003,3160.000000,1,114392.000,'1','CONFIRMED',NULL,4),
  (3009,1001,2002,NULL,'MONTH','2026-10','TRANSPORT','公路运输',58640.000000,'t·km','SUPPLY','SC-1001-202610-02',6013,0.078000,1,4573.920,'3','CONFIRMED',NULL,4),
  (3010,1001,2002,2103,'MONTH','2026-11','ENERGY','电力（外购）',611.800000,'万kWh','METER','MTR-1001-202611-01',6001,5703.000000,1,3489095.400,'2','SUBMITTED','2026-11-26 16:30:00',4),
  (3011,1002,2003,2106,'MONTH','2026-09','ENERGY','电力（外购）',640.200000,'万kWh','METER','MTR-1002-202609-01',6001,5703.000000,1,3651060.600,'2','CONFIRMED',NULL,6),
  (3012,1002,2003,2106,'MONTH','2026-09','ENERGY','天然气',42.500000,'千m3','METER','MTR-1002-202609-02',6004,2162.000000,1,91885.000,'1','CONFIRMED',NULL,6),
  (3013,1002,2003,NULL,'MONTH','2026-09','MATERIAL','磷酸',560.000000,'t','SUPPLY','SC-1002-202609-01',6008,420.000000,1,235200.000,'3','CONFIRMED',NULL,6),
  (3014,1002,2004,2107,'MONTH','2026-09','MATERIAL','碳酸锂',260.000000,'t','SUPPLY','SC-1002-202609-02',6007,480.000000,1,124800.000,'3','CONFIRMED',NULL,6),
  (3015,1002,2004,NULL,'MONTH','2026-09','TRANSPORT','公路运输',18000.000000,'t·km','SUPPLY','SC-1002-202609-03',6013,0.078000,1,1404.000,'3','CONFIRMED',NULL,6),
  (3016,1002,2003,2106,'MONTH','2026-10','ENERGY','电力（外购）',655.700000,'万kWh','METER','MTR-1002-202610-01',6001,5703.000000,1,3739457.100,'2','CONFIRMED',NULL,6),
  (3017,1002,2003,NULL,'MONTH','2026-10','ENERGY','天然气',45.100000,'千m3','METER','MTR-1002-202610-02',6004,2162.000000,1,97506.200,'1','CONFIRMED',NULL,6),
  (3018,1002,2004,NULL,'MONTH','2026-10','MATERIAL','碳酸锂',270.000000,'t','SUPPLY','SC-1002-202610-01',6007,480.000000,1,129600.000,'3','CONFIRMED',NULL,6),
  (3019,1002,2003,2106,'MONTH','2026-11','ENERGY','电力（外购）',668.900000,'万kWh','METER','MTR-1002-202611-01',6001,5703.000000,1,3814736.700,'2','SUBMITTED','2026-11-26 16:40:00',6),
  (3020,1003,2005,2108,'MONTH','2026-09','ENERGY','电力（外购）',520.400000,'万kWh','METER','MTR-1003-202609-01',6001,5703.000000,1,2967841.200,'2','CONFIRMED',NULL,8),
  (3021,1003,2005,2109,'MONTH','2026-09','ENERGY','原煤',180.000000,'t','MANUAL','BD-1003-202609-02',6002,1930.000000,1,347400.000,'1','CONFIRMED',NULL,8),
  (3022,1003,2005,NULL,'MONTH','2026-09','MATERIAL','磷酸',1200.000000,'t','SUPPLY','SC-1003-202609-01',6008,420.000000,1,504000.000,'3','CONFIRMED',NULL,8),
  (3023,1003,2005,NULL,'MONTH','2026-09','TRANSPORT','铁路运输',42000.000000,'t·km','SUPPLY','SC-1003-202609-02',6014,0.036000,1,1512.000,'3','CONFIRMED',NULL,8),
  (3024,1003,2005,2108,'MONTH','2026-10','ENERGY','电力（外购）',538.800000,'万kWh','METER','MTR-1003-202610-01',6001,5703.000000,1,3072776.400,'2','CONFIRMED',NULL,8),
  (3025,1003,2005,NULL,'MONTH','2026-10','ENERGY','原煤',175.000000,'t','MANUAL','BD-1003-202610-02',6002,1930.000000,1,337750.000,'1','CONFIRMED',NULL,8),
  (3026,1003,2005,2108,'MONTH','2026-11','ENERGY','电力（外购）',551.200000,'万kWh','METER','MTR-1003-202611-01',6001,5703.000000,1,3143493.600,'2','SUBMITTED','2026-11-26 16:50:00',8),
  (3027,1003,2006,2108,'MONTH','2026-10','MATERIAL','磷酸',430.000000,'t','SUPPLY','SC-1003-202610-01',6008,420.000000,1,180600.000,'3','CONFIRMED',NULL,8),
  (3028,1004,2007,2111,'MONTH','2026-09','ENERGY','电力（外购）',4210.600000,'万kWh','METER','MTR-1004-202609-01',6001,5703.000000,1,24013051.800,'2','CONFIRMED',NULL,9),
  (3029,1004,2007,2111,'MONTH','2026-09','PROCESS','电解铝工艺排放(阳极效应)',6200.000000,'t','MANUAL','PC-1004-202609-01',6009,650.000000,1,4030000.000,'1','CONFIRMED',NULL,9),
  (3030,1004,2007,2112,'MONTH','2026-09','ENERGY','天然气',220.000000,'千m3','METER','MTR-1004-202609-02',6004,2162.000000,1,475640.000,'1','CONFIRMED',NULL,9),
  (3031,1004,2007,NULL,'MONTH','2026-09','TRANSPORT','公路运输',96000.000000,'t·km','SUPPLY','SC-1004-202609-01',6013,0.078000,1,7488.000,'3','CONFIRMED',NULL,9),
  (3032,1004,2007,2111,'MONTH','2026-10','ENERGY','电力（外购）',4336.400000,'万kWh','METER','MTR-1004-202610-01',6001,5703.000000,1,24730489.200,'2','CONFIRMED',NULL,9),
  (3033,1004,2007,2111,'MONTH','2026-10','PROCESS','电解铝工艺排放(阳极效应)',6300.000000,'t','MANUAL','PC-1004-202610-01',6009,650.000000,1,4095000.000,'1','CONFIRMED',NULL,9),
  (3034,1004,2007,NULL,'MONTH','2026-10','ENERGY','天然气',235.000000,'千m3','METER','MTR-1004-202610-02',6004,2162.000000,1,508070.000,'1','CONFIRMED',NULL,9),
  (3035,1007,2010,2117,'MONTH','2026-10','ENERGY','原煤(发电)',482600.000000,'t','METER','MTR-1007-202610-01',6002,1930.000000,1,931418000.000,'1','CONFIRMED',NULL,12),
  (3036,1007,2010,NULL,'MONTH','2026-10','ENERGY','柴油',120.000000,'t','MANUAL','BD-1007-202610-02',6003,3160.000000,1,379200.000,'1','CONFIRMED',NULL,12),
  (3037,1007,2010,2117,'MONTH','2026-09','ENERGY','原煤(发电)',468900.000000,'t','METER','MTR-1007-202609-01',6002,1930.000000,1,904977000.000,'1','CONFIRMED',NULL,12),
  (3038,1007,2010,2117,'MONTH','2026-11','ENERGY','原煤(发电)',495100.000000,'t','METER','MTR-1007-202611-01',6002,1930.000000,1,955543000.000,'1','SUBMITTED','2026-11-26 17:00:00',12),
  (3039,1008,2011,2118,'MONTH','2026-10','ENERGY','原煤',8600.000000,'t','METER','MTR-1008-202610-01',6002,1930.000000,1,16598000.000,'1','CONFIRMED',NULL,13),
  (3040,1008,2011,2119,'MONTH','2026-10','ENERGY','电力（外购）',210.000000,'万kWh','METER','MTR-1008-202610-02',6001,5703.000000,1,1197630.000,'2','CONFIRMED',NULL,13),
  (3041,1008,2011,2118,'MONTH','2026-10','PROCESS','煤气化制氢工艺排放',1500.000000,'t','MANUAL','PC-1008-202610-01',6012,9800.000000,1,14700000.000,'1','CONFIRMED',NULL,13),
  (3042,1008,2011,2118,'MONTH','2026-11','ENERGY','原煤',8700.000000,'t','METER','MTR-1008-202611-01',6002,1930.000000,1,16791000.000,'1','SUBMITTED','2026-11-26 17:10:00',13),
  (3043,1005,2008,2113,'MONTH','2026-09','ENERGY','电力（外购）',2280.400000,'万kWh','METER','MTR-1005-202609-01',6001,5703.000000,1,13005121.200,'2','CONFIRMED',NULL,10),
  (3044,1005,2008,2114,'MONTH','2026-09','ENERGY','天然气',510.000000,'千m3','METER','MTR-1005-202609-02',6004,2162.000000,1,1102620.000,'1','CONFIRMED',NULL,10),
  (3045,1005,2008,2113,'MONTH','2026-09','PROCESS','电弧炉炼钢',5800.000000,'t','MANUAL','PC-1005-202609-01',6010,420.000000,1,2436000.000,'1','CONFIRMED',NULL,10),
  (3046,1005,2008,NULL,'MONTH','2026-09','TRANSPORT','公路运输',72000.000000,'t·km','SUPPLY','SC-1005-202609-01',6013,0.078000,1,5616.000,'3','CONFIRMED',NULL,10),
  (3047,1006,2009,2115,'MONTH','2026-10','PROCESS','熟料烧成(石灰石分解)',62000.000000,'t','MANUAL','PC-1006-202610-01',6011,530.000000,1,32860000.000,'1','CONFIRMED',NULL,11),
  (3048,1006,2009,2115,'MONTH','2026-10','ENERGY','原煤',8500.000000,'t','METER','MTR-1006-202610-01',6002,1930.000000,1,16405000.000,'1','CONFIRMED',NULL,11),
  (3049,1006,2009,2116,'MONTH','2026-10','ENERGY','电力（外购）',386.400000,'万kWh','METER','MTR-1006-202610-02',6001,5703.000000,1,2203639.200,'2','CONFIRMED',NULL,11),
  (3050,1010,2013,2120,'MONTH','2026-09','ENERGY','电力（外购）',720.600000,'万kWh','METER','MTR-1010-202609-01',6001,5703.000000,1,4109581.800,'2','CONFIRMED',NULL,14),
  (3051,1010,2014,2121,'MONTH','2026-09','ENERGY','天然气',96.000000,'千m3','METER','MTR-1010-202609-02',6004,2162.000000,1,207552.000,'1','CONFIRMED',NULL,14),
  (3052,1010,2013,NULL,'MONTH','2026-09','MATERIAL','镍钴原料隐含碳',610.000000,'t','SUPPLY','SC-1010-202609-01',6018,620.000000,1,378200.000,'3','CONFIRMED',NULL,14),
  (3053,1010,2013,NULL,'MONTH','2026-09','TRANSPORT','公路运输',9600.000000,'t·km','SUPPLY','SC-1010-202609-02',6013,0.078000,1,748.800,'3','CONFIRMED',NULL,14),
  (3054,1013,2017,2123,'MONTH','2026-10','ENERGY','原煤',320.000000,'t','METER','MTR-1013-202610-01',6002,1930.000000,1,617600.000,'1','CONFIRMED',NULL,16),
  (3055,1013,2017,NULL,'MONTH','2026-10','ENERGY','电力（外购）',214.600000,'万kWh','METER','MTR-1013-202610-02',6001,5703.000000,1,1223863.800,'2','CONFIRMED',NULL,16),
  (3056,1013,2017,NULL,'MONTH','2026-10','MATERIAL','磷酸',880.000000,'t','SUPPLY','SC-1013-202610-01',6008,420.000000,1,369600.000,'3','CONFIRMED',NULL,16),
  (3057,1011,2015,2122,'MONTH','2026-10','ENERGY','电力（外购）',3980.200000,'万kWh','METER','MTR-1011-202610-01',6001,5703.000000,1,22699080.600,'2','CONFIRMED',NULL,15),
  (3058,1011,2015,2122,'MONTH','2026-10','PROCESS','电解铝工艺排放(阳极效应)',5800.000000,'t','MANUAL','PC-1011-202610-01',6009,650.000000,1,3770000.000,'1','CONFIRMED',NULL,15),
  (3059,1014,2018,2124,'MONTH','2026-10','ENERGY','电力（外购）',722.500000,'万kWh','METER','MTR-1014-202610-01',6001,5703.000000,1,4120417.500,'2','CONFIRMED',NULL,17),
  (3060,1014,2018,NULL,'MONTH','2026-10','ENERGY','原煤',1650.000000,'t','METER','MTR-1014-202610-02',6002,1930.000000,1,3184500.000,'1','CONFIRMED',NULL,17);

-- ----------------------------------------------------------------------------
-- 10.8 化验单主表与明细（多模态视觉识别演示数据，含出国出口产品批次）
-- ----------------------------------------------------------------------------
INSERT INTO `lab_report` (`id`,`org_id`,`report_no`,`report_name`,`sample_type`,`sample_date`,`test_date`,`lab_name`,`file_id`,`ocr_engine`,`vision_engine`,`vision_model`,`vision_prompt`,`ocr_result_json`,`raw_result_json`,`ocr_confidence`,`parse_status`,`confirm_by`,`confirm_time`,`deleted`) VALUES
  (4001,1001,'LAB-2026-1001','盘州一矿原煤低位发热量化验单','原煤','2026-09-01','2026-09-03','贵州省煤质检测中心',7001,'PADDLE','QWEN_VL','qwen-vl-plus','识别低位发热量、灰分、全硫、含碳量，输出JSON','{"net_calorific":23.45,"ash":12.30,"sulfur":0.62,"carbon":58.10}','{"text":"检测结论：发热量23.45MJ/kg"}',0.9721,'CONFIRMED',4,'2026-09-04 10:12:00',0),
  (4002,1001,'LAB-2026-1002','红果洗选厂精煤检验报告','精煤','2026-09-05','2026-09-06','贵州省煤质检测中心',7002,'PADDLE','QWEN_VL','qwen-vl-plus','识别精煤灰分、挥发分与发热量','{"net_calorific":26.80,"ash":9.20,"volatile":20.40}','{"text":"精煤发热量26.80MJ/kg"}',0.9640,'CONFIRMED',4,'2026-09-07 08:40:00',0),
  (4003,1002,'LAB-2026-1003','碳酸锂主含量与杂质化验单','碳酸锂','2026-09-10','2026-09-11','中科院地化所分析中心',7003,'ALIYUN',NULL,NULL,NULL,'{"li2co3_purity":99.20,"na":0.012,"fe":0.008}','{"text":"Li2CO3 99.20%"}',0.9812,'CONFIRMED',6,'2026-09-12 09:05:00',0),
  (4004,1002,'LAB-2026-1004','磷酸铁锂前驱体批次检测单','前驱体','2026-09-15','2026-09-16','中科院地化所分析中心',7004,'ALIYUN','QWEN_VL','qwen-vl-plus','识别NCM/LFP前驱体镍钴锰含量与水分','{"ni":22.30,"co":11.10,"mn":10.80,"moisture":0.42}','null',0.9570,'PARSED',NULL,NULL,0),
  (4005,1002,'LAB-2026-1005','出口德国正极材料杂质分析单','前驱体','2026-10-08','2026-10-09','SGS 广州实验室',7005,'ALIYUN','QWEN_VL','qwen-vl-plus','按欧盟电池法案口径识别杂质限值','{"cu":0.0004,"zn":0.0003,"fe":0.0021}','{"text":"杂质全部低于限值"}',0.9744,'CONFIRMED',6,'2026-10-10 14:22:00',0),
  (4006,1003,'LAB-2026-1006','磷酸二铵养分含量化验单','磷酸二铵','2026-09-18','2026-09-19','贵州磷化工质检中心',7006,'PADDLE',NULL,NULL,NULL,'{"n":18.00,"p2o5":46.00,"moisture":1.10}','{"text":"N18-P2O5 46"}',0.9680,'CONFIRMED',6,'2026-09-20 16:30:00',0),
  (4007,1003,'LAB-2026-1007','出口欧洲磷酸二铵卫生指标检测','磷酸二铵','2026-10-12','2026-10-13','SGS 广州实验室',7007,'ALIYUN','QWEN_VL','qwen-vl-plus','识别重金属与氟含量','{"cd":0.50,"hg":0.02,"as":3.10,"f":1.20}','{"text":"符合欧盟限量"}',0.9806,'CONFIRMED',6,'2026-10-14 11:00:00',0),
  (4008,1004,'LAB-2026-1008','电解铝液成分光谱分析单','铝液','2026-09-25','2026-09-26','国家铝镁质检中心',7008,'ALIYUN',NULL,NULL,NULL,'{"al":99.70,"fe":0.10,"si":0.06}','{"text":"AL99.7"}',0.9699,'CONFIRMED',9,'2026-09-27 09:12:00',0),
  (4009,1004,'LAB-2026-1009','出口德国原铝锭质量证明','铝液','2026-10-20','2026-10-21','SGS 上海实验室',7009,'ALIYUN','QWEN_VL','qwen-vl-plus','识别铝锭牌号与杂质','{"al":99.85,"fe":0.08,"si":0.05}','null',0.9760,'PARSED',NULL,NULL,0),
  (4010,1005,'LAB-2026-1010','优特钢棒材化学成分分析','精煤','2026-09-28','2026-09-29','贵州省钢铁质检中心',7010,'PADDLE',NULL,NULL,NULL,'{"c":0.42,"mn":0.75,"si":0.25}','{"text":"C0.42 Mn0.75"}',0.9610,'CONFIRMED',10,'2026-09-30 08:40:00',0),
  (4011,1006,'LAB-2026-1011','水泥熟料游离氧化钙检测单','精煤','2026-10-05','2026-10-06','贵州省建材质检站',7011,'PADDLE',NULL,NULL,NULL,'{"fcao":1.05,"so3":2.20}','null',0.9550,'PARSED',NULL,NULL,0),
  (4012,1008,'LAB-2026-1012','煤气化制氢原料煤灰熔点化验单','原煤','2026-10-10','2026-10-11','贵州省煤质检测中心',7012,'PADDLE','QWEN_VL','qwen-vl-plus','识别灰熔点与硫含量','{"ash_melting":1350,"sulfur":0.88}','{"text":"灰熔点1350℃"}',0.9785,'CONFIRMED',13,'2026-10-12 15:20:00',0),
  (4013,1010,'LAB-2026-1013','NCM811前驱体主元素化验单','前驱体','2026-10-14','2026-10-15','SGS 上海实验室',7013,'ALIYUN','QWEN_VL','qwen-vl-plus','识别Ni/Co/Mn比例与水分','{"ni":80.20,"co":8.10,"mn":8.30,"moisture":0.35}','{"text":"Ni0.8 Co0.1 Mn0.1"}',0.9801,'CONFIRMED',14,'2026-10-16 10:10:00',0),
  (4014,1010,'LAB-2026-1014','出口德国三元前驱体杂质批次单','前驱体','2026-10-21','2026-10-22','SGS 广州实验室',7014,'ALIYUN','QWEN_VL','qwen-vl-plus','按德国GX口径核对杂质','{"cu":0.0002,"zn":0.0002,"fe":0.0015}','null',0.9730,'PARSED',NULL,NULL,0),
  (4015,1011,'LAB-2026-1015','遵义铝业铝液成分分析单','铝液','2026-10-18','2026-10-19','国家铝镁质检中心',7015,'ALIYUN',NULL,NULL,NULL,'{"al":99.72,"fe":0.09,"si":0.05}','{"text":"合格"}',0.9670,'CONFIRMED',15,'2026-10-20 09:30:00',0),
  (4016,1013,'LAB-2026-1016','磷酸一铵养分含量化验单','磷酸二铵','2026-10-08','2026-10-09','贵州磷化工质检中心',7016,'PADDLE',NULL,NULL,NULL,'{"n":11.50,"p2o5":52.00,"moisture":0.90}','{"text":"N11.5-P2O5 52"}',0.9652,'CONFIRMED',16,'2026-10-10 11:12:00',0),
  (4017,1014,'LAB-2026-1017','干沟桥洗选厂精煤出口批次化验','精煤','2026-10-06','2026-10-07','贵州省煤质检测中心',7017,'PADDLE','QWEN_VL','qwen-vl-plus','识别出口精煤发热量与灰分','{"net_calorific":27.10,"ash":8.80,"sulfur":0.55}','null',0.9790,'CONFIRMED',17,'2026-10-08 08:00:00',0),
  (4018,1001,'LAB-2026-1018','出口德国精煤微量元素检测单','精煤','2026-10-15','2026-10-16','SGS 广州实验室',7018,'ALIYUN','QWEN_VL','qwen-vl-plus','识别出口精煤汞铅砷元素','{"hg":0.01,"pb":5.20,"as":1.40}','{"text":"低于限值"}',0.9755,'CONFIRMED',4,'2026-10-17 14:40:00',0),
  (4019,1002,'LAB-2026-1019','出口美国磷酸铁锂重金属检测','碳酸锂','2026-10-25','2026-10-26','SGS 上海实验室',7019,'ALIYUN','QWEN_VL','qwen-vl-plus','按美国TSCA口径核对重金属','{"pb":0.0003,"mercury":0.00002,"cadmium":0.00005}','null',0.9820,'PARSED',NULL,NULL,0),
  (4020,1004,'LAB-2026-1020','出口意大利铝锭PFC工艺核查样','铝液','2026-10-27','2026-10-28','SGS 上海实验室',7020,'ALIYUN',NULL,NULL,NULL,'{"al":99.80,"pfc":0.06}','{"text":"阳极效应正常"}',0.9710,'CONFIRMED',9,'2026-10-29 10:00:00',0),
  (4021,1005,'LAB-2026-1021','出口中东优特钢力学性能化验单','精煤','2026-10-22','2026-10-23','贵州省钢铁质检中心',7021,'PADDLE',NULL,NULL,NULL,'{"yield":420,"tensile":600}','{"text":"屈服420MPa"}',0.9580,'CONFIRMED',10,'2026-10-24 09:20:00',0),
  (4022,1006,'LAB-2026-1022','出口澳洲水泥氯离子检测单','精煤','2026-10-26','2026-10-27','贵州省建材质检站',7022,'PADDLE',NULL,NULL,NULL,'{"chloride":0.012,"mgo":2.10}','null',0.9520,'PARSED',NULL,NULL,0),
  (4023,1008,'LAB-2026-1023','出口东南亚灰氢纯度化验单','原煤','2026-10-28','2026-10-29','贵州省化工质检中心',7023,'PADDLE','QWEN_VL','qwen-vl-plus','识别氢气纯度与CO含量','{"h2_purity":99.90,"co":0.01}','{"text":"H2 99.9"}',0.9770,'CONFIRMED',13,'2026-10-30 16:00:00',0),
  (4024,1001,'LAB-2026-1024','原煤全水分快速化验','原煤','2026-11-03','2026-11-03','盘州一矿自检测中心',7024,'PADDLE',NULL,NULL,NULL,'{"total_moisture":7.20,"ash":14.10}','null',0.9490,'FAILED',NULL,NULL,0),
  (4025,1002,'LAB-2026-1025','前驱体粒度分布检测单','前驱体','2026-11-05','2026-11-06','中科院地化所分析中心',7025,'ALIYUN','QWEN_VL','qwen-vl-plus','识别D50粒度与比表面积','{"d50":6.20,"bet":18.40}','{"text":"D50 6.2um"}',0.9860,'CONFIRMED',6,'2026-11-07 13:10:00',0);

INSERT INTO `lab_report_item` (`id`,`report_id`,`item_name`,`item_value`,`unit`,`test_method`,`confidence`,`manual_fixed`) VALUES
  (4101,4001,'低位发热量',23.450000,'MJ/kg','GB/T 213',0.9820,0),
  (4102,4001,'灰分',12.300000,'%','GB/T 212',0.9680,0),
  (4103,4001,'全硫',0.620000,'%','GB/T 214',0.9510,1),
  (4104,4001,'含碳量',58.100000,'%','GB/T 476',0.9720,0),
  (4105,4002,'低位发热量',26.800000,'MJ/kg','GB/T 213',0.9770,0),
  (4106,4002,'灰分',9.200000,'%','GB/T 212',0.9620,0),
  (4107,4002,'挥发分',20.400000,'%','GB/T 212',0.9550,0),
  (4108,4003,'碳酸锂主含量',99.200000,'%','GB/T 11075',0.9850,0),
  (4109,4003,'钠含量',0.012000,'%','ICP-OES',0.9730,0),
  (4110,4003,'铁含量',0.008000,'%','ICP-OES',0.9700,0),
  (4111,4004,'镍含量',22.300000,'%','ICP-OES',0.9610,0),
  (4112,4004,'钴含量',11.100000,'%','ICP-OES',0.9590,0),
  (4113,4004,'锰含量',10.800000,'%','ICP-OES',0.9570,0),
  (4114,4004,'水分',0.420000,'%','GB/T 606',0.9510,0),
  (4115,4005,'铜含量',0.000400,'%','ICP-MS',0.9790,0),
  (4116,4005,'锌含量',0.000300,'%','ICP-MS',0.9760,0),
  (4117,4005,'铁含量',0.002100,'%','ICP-MS',0.9740,0),
  (4118,4006,'总氮',18.000000,'%','GB/T 10209',0.9710,0),
  (4119,4006,'有效五氧化二磷',46.000000,'%','GB/T 10209',0.9660,0),
  (4120,4006,'水分',1.100000,'%','GB/T 10209',0.9630,0),
  (4121,4007,'镉',0.500000,'mg/kg','ICP-MS',0.9830,0),
  (4122,4007,'汞',0.020000,'mg/kg','ICP-MS',0.9800,0),
  (4123,4007,'砷',3.100000,'mg/kg','ICP-MS',0.9780,0),
  (4124,4007,'氟',1.200000,'mg/kg','GB/T 5009',0.9750,0),
  (4125,4008,'铝含量',99.700000,'%','GB/T 1196',0.9720,0),
  (4126,4008,'铁含量',0.100000,'%','GB/T 1196',0.9680,0),
  (4127,4008,'硅含量',0.060000,'%','GB/T 1196',0.9650,0),
  (4128,4009,'铝含量',99.850000,'%','EN 573',0.9810,0),
  (4129,4009,'铁含量',0.080000,'%','EN 573',0.9790,0),
  (4130,4009,'硅含量',0.050000,'%','EN 573',0.9770,0),
  (4131,4010,'碳含量',0.420000,'%','GB/T 223',0.9680,0),
  (4132,4010,'锰含量',0.750000,'%','GB/T 223',0.9640,0),
  (4133,4010,'硅含量',0.250000,'%','GB/T 223',0.9610,0),
  (4134,4011,'游离氧化钙',1.050000,'%','GB/T 176',0.9580,0),
  (4135,4011,'三氧化硫',2.200000,'%','GB/T 176',0.9550,0),
  (4136,4012,'灰熔点',1350.000000,'℃','GB/T 219',0.9790,0),
  (4137,4012,'全硫',0.880000,'%','GB/T 214',0.9760,0),
  (4138,4013,'镍含量',80.200000,'%','ICP-OES',0.9850,0),
  (4139,4013,'钴含量',8.100000,'%','ICP-OES',0.9820,0),
  (4140,4013,'锰含量',8.300000,'%','ICP-OES',0.9810,0),
  (4141,4013,'水分',0.350000,'%','GB/T 606',0.9780,0),
  (4142,4014,'铜含量',0.000200,'%','ICP-MS',0.9780,0),
  (4143,4014,'锌含量',0.000200,'%','ICP-MS',0.9760,0),
  (4144,4014,'铁含量',0.001500,'%','ICP-MS',0.9740,0),
  (4145,4015,'铝含量',99.720000,'%','GB/T 1196',0.9700,0),
  (4146,4015,'铁含量',0.090000,'%','GB/T 1196',0.9670,0),
  (4147,4015,'硅含量',0.050000,'%','GB/T 1196',0.9660,0),
  (4148,4016,'总氮',11.500000,'%','GB/T 10209',0.9680,0),
  (4149,4016,'有效五氧化二磷',52.000000,'%','GB/T 10209',0.9650,0),
  (4150,4016,'水分',0.900000,'%','GB/T 10209',0.9630,0),
  (4151,4017,'低位发热量',27.100000,'MJ/kg','GB/T 213',0.9800,0),
  (4152,4017,'灰分',8.800000,'%','GB/T 212',0.9770,0),
  (4153,4017,'全硫',0.550000,'%','GB/T 214',0.9750,0),
  (4154,4018,'汞',0.010000,'mg/kg','ICP-MS',0.9790,0),
  (4155,4018,'铅',5.200000,'mg/kg','ICP-MS',0.9770,0),
  (4156,4018,'砷',1.400000,'mg/kg','ICP-MS',0.9750,0),
  (4157,4019,'铅',0.000300,'%','ICP-MS',0.9840,0),
  (4158,4019,'汞',0.000020,'%','ICP-MS',0.9810,0),
  (4159,4019,'镉',0.000050,'%','ICP-MS',0.9800,0),
  (4160,4020,'铝含量',99.800000,'%','EN 573',0.9760,0),
  (4161,4020,'PFC当量',0.060000,'t/批','实测',0.9700,0),
  (4162,4021,'屈服强度',420.000000,'MPa','GB/T 228',0.9640,0),
  (4163,4021,'抗拉强度',600.000000,'MPa','GB/T 228',0.9620,0),
  (4164,4022,'氯离子',0.012000,'%','GB/T 176',0.9570,0),
  (4165,4022,'氧化镁',2.100000,'%','GB/T 176',0.9550,0),
  (4166,4023,'氢气纯度',99.900000,'%','GB/T 3634',0.9800,0),
  (4167,4023,'一氧化碳',0.010000,'%','GB/T 3634',0.9780,0),
  (4168,4024,'全水分',7.200000,'%','GB/T 211',0.9490,0),
  (4169,4024,'灰分',14.100000,'%','GB/T 212',0.9470,0),
  (4170,4025,'D50粒度',6.200000,'μm','激光粒度法',0.9840,0),
  (4171,4025,'比表面积',18.400000,'m2/g','BET法',0.9820,0);

-- ----------------------------------------------------------------------------
-- 10.9 供应链协同：伙伴 / 物料流转 / 协同任务 / 合同（含国外出口客户与供应商）
-- ----------------------------------------------------------------------------
INSERT INTO `sc_supplier` (`id`,`org_id`,`partner_type`,`name`,`credit_code`,`contact_name`,`contact_phone`,`material_scope`,`region`,`status`) VALUES
  (4201,1001,'SUPPLIER','贵州电网有限责任公司','91520000214746741X','王劲松','0851-85598801','购电（范围二）','贵州贵阳','ENABLED'),
  (4202,1001,'SUPPLIER','贵州煤机制造有限公司','91520100709312345A','刘建','0851-84501234','采掘设备与备件','贵州贵阳','ENABLED'),
  (4203,1002,'SUPPLIER','天齐锂业股份有限公司','915109006217812345','张晴','0825-2260001','电池级碳酸锂','四川遂宁','ENABLED'),
  (4204,1002,'SUPPLIER','湖北万润新能源科技股份有限公司','914203006885001234','陈磊','0719-8102888','磷酸铁','湖北十堰','ENABLED'),
  (4205,1003,'SUPPLIER','息烽磷矿有限责任公司','915201226012345678','周明','0851-87720888','磷矿石','贵州息烽','ENABLED'),
  (4206,1004,'SUPPLIER','中国铝业股份有限公司贵州分公司','91520000601765234X','杨柳','0851-84301666','氧化铝','贵州贵阳','ENABLED'),
  (4207,1004,'SUPPLIER','贵阳铝镁设计研究院炭素厂','91520100622345678Y','郑波','0851-85551230','预焙阳极','贵州贵阳','ENABLED'),
  (4208,1005,'SUPPLIER','贵州再生资源回收有限公司','915201226234567890','何伟','0851-87756688','废钢','贵州贵阳','ENABLED'),
  (4209,1006,'SUPPLIER','水城石灰石矿业有限公司','915202216245678901','马林','0858-8660123','石灰石','贵州六盘水','ENABLED'),
  (4210,1007,'SUPPLIER','贵州盘江精煤股份有限公司','915202225678901234','罗强','0858-8601234','动力原煤','贵州盘州','ENABLED'),
  (4211,1008,'SUPPLIER','贵州黔能矿业有限责任公司','915202225678901235','赵峰','0858-8605678','气化原煤','贵州盘州','ENABLED'),
  (4212,1010,'SUPPLIER','金川集团股份有限公司','916200005678901236','孙海','0935-8811234','镍钴原料','甘肃金昌','ENABLED'),
  (4213,1011,'SUPPLIER','中国铝业股份有限公司遵义分公司','915203006789012347','吴敏','0851-28651234','氧化铝','贵州遵义','ENABLED'),
  (4214,1013,'SUPPLIER','息烽磷矿有限责任公司','915201226012345678','周明','0851-87720888','磷矿石','贵州息烽','ENABLED'),
  (4215,1014,'SUPPLIER','贵州电网有限责任公司','91520000214746741X','王劲松','0851-85598801','购电（范围二）','贵州贵阳','ENABLED'),
  (4216,1001,'CUSTOMER','蒂森克虏伯钢铁欧洲公司','DE-NIPPONSTEEL-001','Hans Müller','+49-3-6867-4111','精煤（洗选产品）','德国汉堡','ENABLED'),
  (4217,1001,'CUSTOMER','POSCO International','KR-POSCOINT-2201','朴成宇','+82-2-3457-0114','精煤（洗选产品）','韩国首尔','ENABLED'),
  (4218,1001,'CUSTOMER','Tata Steel Europe B.V.','NL-TATASTEEL-9102','Jan de Vries','+31-10-4120000','精煤（洗选产品）','荷兰鹿特丹','ENABLED'),
  (4219,1002,'CUSTOMER','BASF SE','DE-BASF-LUD-001','Markus Weber','+49-621-60-0','磷酸铁锂正极材料','德国路德维希港','ENABLED'),
  (4220,1002,'CUSTOMER','Northvolt AB','SE-NORTHVOLT-002','Erik Johansson','+46-8-50160000','磷酸铁锂正极材料','瑞典斯德哥尔摩','ENABLED'),
  (4221,1002,'CUSTOMER','Tesla, Inc.','US-TESLA-AUS-1','David Miller','+1-510-249-3000','磷酸铁锂正极材料','美国得克萨斯州','ENABLED'),
  (4222,1002,'CUSTOMER','Northvolt AB','DE-PANASONIC-EN','Lars Nilsson','+49-6-6908-1121','三元前驱体（NCM622）','荷兰鹿特丹','ENABLED'),
  (4223,1002,'CUSTOMER','LG Energy Solution','KR-LGES-SEO-01','Kim Minjun','+82-2-3773-1114','三元前驱体（NCM622）','韩国首尔','ENABLED'),
  (4224,1003,'CUSTOMER','HELM AG','DE-HELM-HAM-01','Lukas Brandt','+49-40-23750','磷酸二铵（DAP）','德国汉堡','ENABLED'),
  (4225,1003,'CUSTOMER','Soufflet Négoce','FR-SOUFFLET-01','Antoine Martin','+33-3-25543210','磷酸二铵（DAP）','法国马赛','ENABLED'),
  (4226,1003,'CUSTOMER','越南化肥进出口总公司','VN-VINACHEM-01','Nguyen Van Hai','+84-24-38251234','磷酸二铵（DAP）','越南河内','ENABLED'),
  (4227,1004,'CUSTOMER','Trimet Aluminium SE','DE-TRIMET-ESS-1','Klaus Scholz','+49-201-366-0','原铝锭','德国埃森','ENABLED'),
  (4228,1004,'CUSTOMER','Raffmetal S.p.A.','IT-RAFFMETAL-01','Marco Bianchi','+39-030-2501111','原铝锭','意大利布雷西亚','ENABLED'),
  (4229,1005,'CUSTOMER','阿联酋海湾特钢贸易公司','AE-GULFSTEEL-01','Omar Al Mansouri','+971-4-3321234','优特钢棒材','阿联酋迪拜','ENABLED'),
  (4230,1005,'CUSTOMER','德国西南特钢经销集团','DE-SWSTEEL-002','Thomas Klein','+49-711-660000','优特钢棒材','德国斯图加特','ENABLED'),
  (4231,1006,'CUSTOMER','Boral Limited','AU-BORAL-SYD-1','James Wright','+61-2-9220-6300','P.O 42.5 水泥','澳大利亚悉尼','ENABLED'),
  (4232,1006,'CUSTOMER','迪拜海湾建材公司','AE-GULFBUILD-01','Ahmed Al Farsi','+971-4-8861234','P.O 42.5 水泥','阿联酋迪拜','ENABLED'),
  (4233,1008,'CUSTOMER','新加坡氢能控股私人有限公司','SG-H2ENERGY-01','Tan Wei Ming','+65-68881234','高纯灰氢','新加坡','ENABLED'),
  (4234,1008,'CUSTOMER','阿布扎比国家能源公司','AE-TAQAH-001','Saeed Al Dhaheri','+971-2-6943333','高纯灰氢','阿联酋阿布扎比','ENABLED'),
  (4235,1010,'CUSTOMER','Redwood Materials, Inc.','US-REDWOOD-NV1','Kevin Stone','+1-775-8900000','三元前驱体（NCM811）','美国内华达州','ENABLED'),
  (4236,1010,'CUSTOMER','优美科新能源材料','DE-SUMITOMOME-1','Pierre Dubois','+49-3-3436-7701','钴酸锂正极材料','德国汉堡','ENABLED'),
  (4237,1010,'CUSTOMER','三星SDI株式会社','KR-SAMSUNGSDI-1','Lee Junho','+82-31-210-7114','三元前驱体（NCM811）','韩国水原','ENABLED'),
  (4238,1011,'CUSTOMER','欧盟铝业采购联盟','DE-EUALU-001','Peter Wagner','+49-203-60000','原铝锭','德国杜伊斯堡','ENABLED'),
  (4239,1013,'CUSTOMER','德国绿色化肥贸易有限公司','DE-GREENFERT-01','Anna Fischer','+49-40-8812345','磷酸一铵（MAP）','德国汉堡','ENABLED'),
  (4240,1014,'CUSTOMER','浦项制铁国际株式会社','KR-POSCOINT-2202','崔志浩','+82-2-3457-0114','精煤（洗选产品）','韩国首尔','ENABLED');

INSERT INTO `sc_material_flow` (`id`,`org_id`,`partner_id`,`flow_type`,`material_name`,`quantity`,`unit`,`period`,`transport_mode`,`transport_distance`,`allocated_emission`,`status`) VALUES
  (4301,1001,4201,'IN','电力',826.400000,'万kWh','2026-09','电网',NULL,4712959.200000,'CONFIRMED'),
  (4302,1001,4202,'IN','采掘设备备件',38.000000,'t','2026-10','公路',210.000000,622.440000,'CONFIRMED'),
  (4303,1001,4216,'OUT','精煤（洗选产品）',62000.000000,'t','2026-10','水运',3180.000000,2368920.000000,'CONFIRMED'),
  (4304,1001,4217,'OUT','精煤（洗选产品）',54000.000000,'t','2026-10','水运',2860.000000,1853280.000000,'CONFIRMED'),
  (4305,1001,4218,'OUT','精煤（洗选产品）',48000.000000,'t','2026-11','水运',10920.000000,6293376.000000,'CONFIRMED'),
  (4306,1002,4203,'IN','电池级碳酸锂',420.000000,'t','2026-09','公路',960.000000,193536.000000,'CONFIRMED'),
  (4307,1002,4204,'IN','磷酸铁',860.000000,'t','2026-10','公路',1180.000000,426216.000000,'CONFIRMED'),
  (4308,1002,4219,'OUT','磷酸铁锂正极材料',2600.000000,'t','2026-10','水运',10980.000000,3426704.000000,'CONFIRMED'),
  (4309,1002,4220,'OUT','磷酸铁锂正极材料',1800.000000,'t','2026-11','水运',11800.000000,2548800.000000,'CONFIRMED'),
  (4310,1002,4221,'OUT','磷酸铁锂正极材料',1200.000000,'t','2026-11','水运',12600.000000,1814400.000000,'CONFIRMED'),
  (4311,1002,4222,'OUT','三元前驱体（NCM622）',940.000000,'t','2026-10','水运',2580.000000,291024.000000,'CONFIRMED'),
  (4312,1003,4205,'IN','磷矿石',42000.000000,'t','2026-09','公路',86.000000,281424.000000,'CONFIRMED'),
  (4313,1003,4224,'OUT','磷酸二铵（DAP）',16000.000000,'t','2026-10','水运',11200.000000,2150400.000000,'CONFIRMED'),
  (4314,1003,4225,'OUT','磷酸二铵（DAP）',9200.000000,'t','2026-10','水运',10600.000000,1170240.000000,'CONFIRMED'),
  (4315,1003,4226,'OUT','磷酸二铵（DAP）',5600.000000,'t','2026-11','水运',1680.000000,112896.000000,'CONFIRMED'),
  (4316,1004,4206,'IN','氧化铝',172000.000000,'t','2026-10','铁路',260.000000,1609920.000000,'CONFIRMED'),
  (4317,1004,4207,'IN','预焙阳极',14800.000000,'t','2026-10','公路',320.000000,369408.000000,'CONFIRMED'),
  (4318,1004,4227,'OUT','原铝锭',12000.000000,'t','2026-11','水运',10980.000000,1581120.000000,'CONFIRMED'),
  (4319,1004,4228,'OUT','原铝锭',8000.000000,'t','2026-11','水运',11200.000000,1075200.000000,'CONFIRMED'),
  (4320,1005,4208,'IN','废钢',8800.000000,'t','2026-09','公路',120.000000,82368.000000,'CONFIRMED'),
  (4321,1005,4229,'OUT','优特钢棒材',3600.000000,'t','2026-10','水运',11200.000000,483840.000000,'CONFIRMED'),
  (4322,1005,4230,'OUT','优特钢棒材',2800.000000,'t','2026-11','水运',10900.000000,365040.000000,'CONFIRMED'),
  (4323,1006,4209,'IN','石灰石',124000.000000,'t','2026-10','公路',45.000000,435240.000000,'CONFIRMED'),
  (4324,1006,4231,'OUT','P.O 42.5 水泥',22000.000000,'t','2026-11','水运',10800.000000,2851200.000000,'CONFIRMED'),
  (4325,1006,4232,'OUT','P.O 42.5 水泥',15000.000000,'t','2026-10','水运',10400.000000,1872000.000000,'CONFIRMED'),
  (4326,1007,4210,'IN','动力原煤',482600.000000,'t','2026-10','铁路',180.000000,3127248.000000,'CONFIRMED'),
  (4327,1007,4210,'IN','动力原煤',468900.000000,'t','2026-09','铁路',180.000000,3034224.000000,'CONFIRMED'),
  (4328,1008,4211,'IN','气化原煤',8600.000000,'t','2026-10','公路',95.000000,63726.000000,'CONFIRMED'),
  (4329,1008,4233,'OUT','高纯灰氢',620.000000,'t','2026-10','水运',1850.000000,137640.000000,'CONFIRMED'),
  (4330,1008,4234,'OUT','高纯灰氢',480.000000,'t','2026-11','水运',2860.000000,164736.000000,'CONFIRMED'),
  (4331,1010,4212,'IN','镍钴原料',610.000000,'t','2026-09','公路',1180.000000,446376.000000,'CONFIRMED'),
  (4332,1010,4235,'OUT','三元前驱体（NCM811）',820.000000,'t','2026-10','水运',12500.000000,1230000.000000,'CONFIRMED'),
  (4333,1010,4236,'OUT','钴酸锂正极材料',420.000000,'t','2026-11','水运',2580.000000,130032.000000,'CONFIRMED'),
  (4334,1010,4237,'OUT','三元前驱体（NCM811）',680.000000,'t','2026-11','水运',2350.000000,191760.000000,'CONFIRMED'),
  (4335,1011,4213,'IN','氧化铝',146000.000000,'t','2026-10','铁路',220.000000,1156320.000000,'CONFIRMED'),
  (4336,1011,4238,'OUT','原铝锭',9800.000000,'t','2026-11','水运',10950.000000,1287720.000000,'CONFIRMED'),
  (4337,1013,4214,'IN','磷矿石',21000.000000,'t','2026-10','公路',65.000000,54540.000000,'CONFIRMED'),
  (4338,1013,4239,'OUT','磷酸一铵（MAP）',8800.000000,'t','2026-11','水运',10900.000000,1151040.000000,'CONFIRMED'),
  (4339,1014,4215,'IN','电力',722.500000,'万kWh','2026-10','电网',NULL,4120417.500000,'CONFIRMED'),
  (4340,1014,4240,'OUT','精煤（洗选产品）',73000.000000,'t','2026-11','水运',2860.000000,2505360.000000,'CONFIRMED'),
  (4341,1001,4216,'OUT','精煤（洗选产品）',57000.000000,'t','2026-09','水运',3180.000000,2177440.000000,'CONFIRMED'),
  (4342,1002,4219,'OUT','磷酸铁锂正极材料',2100.000000,'t','2026-09','水运',10980.000000,2766960.000000,'CONFIRMED'),
  (4343,1004,4227,'OUT','原铝锭',9600.000000,'t','2026-10','水运',10980.000000,1264896.000000,'CONFIRMED'),
  (4344,1008,4233,'OUT','高纯灰氢',540.000000,'t','2026-09','水运',1850.000000,119880.000000,'CONFIRMED'),
  (4345,1010,4237,'OUT','三元前驱体（NCM811）',590.000000,'t','2026-09','水运',2350.000000,166380.000000,'CONFIRMED'),
  (4346,1001,4218,'OUT','精煤（洗选产品）',39000.000000,'t','2026-09','水运',10920.000000,5108400.000000,'CONFIRMED'),
  (4347,1002,4221,'OUT','磷酸铁锂正极材料',980.000000,'t','2026-10','水运',12600.000000,1481760.000000,'CONFIRMED'),
  (4348,1003,4224,'OUT','磷酸二铵（DAP）',12400.000000,'t','2026-09','水运',11200.000000,1666560.000000,'CONFIRMED'),
  (4349,1006,4232,'OUT','P.O 42.5 水泥',12800.000000,'t','2026-09','水运',10400.000000,1597440.000000,'CONFIRMED'),
  (4350,1005,4230,'OUT','优特钢棒材',2200.000000,'t','2026-09','水运',10900.000000,287760.000000,'CONFIRMED'),
  (4351,1002,4203,'IN','电池级碳酸锂',360.000000,'t','2026-11','公路',960.000000,165888.000000,'CONFIRMED'),
  (4352,1004,4206,'IN','氧化铝',158000.000000,'t','2026-11','铁路',260.000000,1478880.000000,'CONFIRMED'),
  (4353,1007,4210,'IN','动力原煤',495100.000000,'t','2026-11','铁路',180.000000,3208248.000000,'CONFIRMED'),
  (4354,1008,4211,'IN','气化原煤',8700.000000,'t','2026-11','公路',95.000000,64534.000000,'CONFIRMED'),
  (4355,1010,4212,'IN','镍钴原料',540.000000,'t','2026-11','公路',1180.000000,395160.000000,'CONFIRMED'),
  (4356,1011,4213,'IN','氧化铝',138000.000000,'t','2026-11','铁路',220.000000,1092960.000000,'CONFIRMED'),
  (4357,1014,4215,'IN','电力',690.800000,'万kWh','2026-11','电网',NULL,3939632.400000,'CONFIRMED'),
  (4358,1001,4217,'OUT','精煤（洗选产品）',46000.000000,'t','2026-11','水运',2860.000000,1578720.000000,'CONFIRMED'),
  (4359,1002,4222,'OUT','三元前驱体（NCM622）',820.000000,'t','2026-11','水运',2580.000000,253872.000000,'CONFIRMED'),
  (4360,1002,4223,'OUT','三元前驱体（NCM622）',670.000000,'t','2026-11','水运',2420.000000,194568.000000,'CONFIRMED'),
  (4361,1003,4225,'OUT','磷酸二铵（DAP）',7800.000000,'t','2026-11','水运',10600.000000,992160.000000,'CONFIRMED'),
  (4362,1003,4226,'OUT','磷酸二铵（DAP）',4700.000000,'t','2026-09','水运',1680.000000,94752.000000,'CONFIRMED'),
  (4363,1004,4228,'OUT','原铝锭',6800.000000,'t','2026-10','水运',11200.000000,913920.000000,'CONFIRMED'),
  (4364,1005,4229,'OUT','优特钢棒材',3100.000000,'t','2026-09','水运',11200.000000,416640.000000,'CONFIRMED'),
  (4365,1006,4231,'OUT','P.O 42.5 水泥',18000.000000,'t','2026-10','水运',10800.000000,2332800.000000,'CONFIRMED'),
  (4366,1008,4234,'OUT','高纯灰氢',410.000000,'t','2026-10','水运',2860.000000,140712.000000,'CONFIRMED'),
  (4367,1010,4235,'OUT','三元前驱体（NCM811）',740.000000,'t','2026-09','水运',12500.000000,1110000.000000,'CONFIRMED'),
  (4368,1010,4236,'OUT','钴酸锂正极材料',360.000000,'t','2026-10','水运',2580.000000,111456.000000,'CONFIRMED'),
  (4369,1011,4238,'OUT','原铝锭',8200.000000,'t','2026-10','水运',10950.000000,1077480.000000,'CONFIRMED'),
  (4370,1013,4239,'OUT','磷酸一铵（MAP）',7200.000000,'t','2026-10','水运',10900.000000,941760.000000,'CONFIRMED'),
  (4371,1014,4240,'OUT','精煤（洗选产品）',66000.000000,'t','2026-10','水运',2860.000000,2265120.000000,'CONFIRMED'),
  (4372,1001,4201,'IN','电力',862.300000,'万kWh','2026-10','电网',NULL,4917694.600000,'CONFIRMED'),
  (4373,1002,4204,'IN','磷酸铁',740.000000,'t','2026-11','公路',1180.000000,366744.000000,'CONFIRMED'),
  (4374,1003,4205,'IN','磷矿石',38000.000000,'t','2026-11','公路',86.000000,254544.000000,'CONFIRMED'),
  (4375,1005,4208,'IN','废钢',7600.000000,'t','2026-11','公路',120.000000,71136.000000,'CONFIRMED'),
  (4376,1006,4209,'IN','石灰石',112000.000000,'t','2026-11','公路',45.000000,393120.000000,'CONFIRMED'),
  (4377,1001,4218,'OUT','精煤（洗选产品）',41000.000000,'t','2026-10','水运',10920.000000,5372640.000000,'CONFIRMED'),
  (4378,1002,4220,'OUT','磷酸铁锂正极材料',1600.000000,'t','2026-10','水运',11800.000000,2265600.000000,'CONFIRMED'),
  (4379,1004,4227,'OUT','原铝锭',10400.000000,'t','2026-09','水运',10980.000000,1370304.000000,'CONFIRMED'),
  (4380,1014,4240,'OUT','精煤（洗选产品）',58000.000000,'t','2026-09','水运',2860.000000,1990560.000000,'CONFIRMED');

INSERT INTO `sc_collab_task` (`id`,`org_id`,`partner_id`,`task_type`,`title`,`content`,`deadline`,`status`) VALUES
  (4401,1002,4219,'DATA_COLLECT','请巴斯夫补充采购周期数据','请提供2026年Q4正极材料采购周期及包装运输方式，用于范围三核算。','2026-12-05 18:00:00','PENDING'),
  (4402,1002,4220,'CONFIRM','确认Northvolt批次氢氟酸限值','确认出口瑞典批次重金属与杂质限值是否符合欧盟电池法案。','2026-12-03 18:00:00','DOING'),
  (4403,1001,4216,'FEEDBACK','德国客户对精煤灰分反馈','出口德国精煤灰分8.8%，请反馈下一季度指标要求。','2026-12-10 18:00:00','DONE'),
  (4404,1003,4224,'DATA_COLLECT','HELM AG 追加运输凭证','请提供汉堡港卸货与内陆转运的运输凭证，补全CBAM证据链。','2026-12-08 18:00:00','PENDING'),
  (4405,1004,4227,'CONFIRM','确认Trimet铝锭PFC口径','请确认原铝锭PFC核算口径并按EU ETS报告。','2026-12-12 18:00:00','PENDING'),
  (4406,1005,4230,'DATA_COLLECT','德国特钢客户碳足迹边界','请确认优特钢棒材交付边界与功能单位。','2026-12-01 18:00:00','OVERDUE'),
  (4407,1006,4231,'FEEDBACK','Boral水泥氯离子指标反馈','出口澳洲水泥氯离子0.012%，客户要求出具英文质检单。','2026-12-15 18:00:00','DOING'),
  (4408,1008,4233,'CONFIRM','新加坡氢气纯度确认','请确认灰氢纯度99.9%与CO含量检测方法。','2026-12-06 18:00:00','PENDING'),
  (4409,1010,4237,'DATA_COLLECT','三星SDI前驱体追溯信息收集','请采集NCM811前驱体镍钴资源产地与隐含碳凭证。','2026-12-20 18:00:00','PENDING'),
  (4410,1011,4238,'CONFIRM','欧盟铝业采购联盟复核铝锭GWP','请复核原铝锭GWP值并出具英文声明。','2026-12-18 18:00:00','DOING'),
  (4411,1013,4239,'FEEDBACK','德国化肥客户MAP养分反馈','出口MAP氮磷养分达标，客户提出包装可回收要求。','2026-12-22 18:00:00','PENDING'),
  (4412,1014,4240,'DATA_COLLECT','浦项精煤微量元素清单','请补充出口精煤汞、铅、砷检测单。','2026-12-02 18:00:00','DONE'),
  (4413,1002,4222,'FEEDBACK','松下NCM622批次确认','确认出口大阪930吨前驱体批次号与湿度。','2026-12-09 18:00:00','PENDING'),
  (4414,1003,4225,'CONFIRM','Soufflet DAP养分确认','确认马赛批次磷酸二铵N/P2O5含量。','2026-12-07 18:00:00','DOING'),
  (4415,1004,4228,'DATA_COLLECT','Raffmetal铝锭物理性能','补充意大利出口铝锭的拉伸性能与化学成分证书。','2026-12-16 18:00:00','PENDING'),
  (4416,1005,4229,'CONFIRM','中东特钢出口BIS认证','确认阿联酋特钢贸易商需提供的SASO/BIS认证。','2026-12-25 18:00:00','PENDING'),
  (4417,1006,4232,'FEEDBACK','迪拜水泥袋装与散装反馈','出口迪拜水泥袋装破损率反馈，协商改为吨袋。','2026-12-11 18:00:00','DONE'),
  (4418,1008,4234,'DATA_COLLECT','TAQA氢能计量凭证','请提供阿布扎比氢能槽车计量凭证。','2026-12-30 18:00:00','PENDING'),
  (4419,1010,4235,'CONFIRM','Redwood回收含量确认','请确认NCM811前驱体回收含量参与边界。','2026-12-19 18:00:00','DOING'),
  (4420,1002,4221,'FEEDBACK','特斯拉磷酸铁锂批次追溯','出口美国LFP批次对应阳极来源与批次号确认。','2026-12-04 18:00:00','PENDING');

INSERT INTO `sc_supplier_contract` (`id`,`org_id`,`partner_id`,`contract_no`,`contract_name`,`contract_type`,`amount`,`sign_date`,`valid_to`,`file_id`,`qualification_url`,`status`) VALUES
  (4501,1001,4216,'CT-2026-1001','精煤年供合同（德国製鉄）','销售',680000000.00,'2026-01-15','2027-12-31',NULL,'/qualify/4216.pdf','VALID'),
  (4502,1001,4217,'CT-2026-1002','精煤销售合同（POSCO）','销售',520000000.00,'2026-02-01','2027-12-31',NULL,'/qualify/4217.pdf','VALID'),
  (4503,1001,4218,'CT-2026-1003','欧洲精煤长期协议（Tata）','长期协议',440000000.00,'2026-02-10','2028-12-31',NULL,'/qualify/4218.pdf','VALID'),
  (4504,1002,4219,'CT-2026-1004','LFP正极材料供货框架（BASF）','销售',980000000.00,'2026-01-20','2027-06-30',NULL,'/qualify/4219.pdf','VALID'),
  (4505,1002,4220,'CT-2026-1005','Northvolt正极材料采购协议','销售',650000000.00,'2026-03-05','2027-12-31',NULL,'/qualify/4220.pdf','VALID'),
  (4506,1002,4221,'CT-2026-1006','Tesla LFP正极供货合同','销售',760000000.00,'2026-03-12','2027-12-31',NULL,'/qualify/4221.pdf','VALID'),
  (4507,1003,4224,'CT-2026-1007','磷酸二铵出口合同（HELM）','销售',360000000.00,'2026-01-25','2026-12-31',NULL,'/qualify/4224.pdf','VALID'),
  (4508,1003,4225,'CT-2026-1008','DAP法国分销协议','销售',240000000.00,'2026-04-01','2027-03-31',NULL,'/qualify/4225.pdf','VALID'),
  (4509,1004,4227,'CT-2026-1009','原铝锭供货合同（Trimet）','销售',510000000.00,'2026-02-14','2026-12-31',NULL,'/qualify/4227.pdf','VALID'),
  (4510,1004,4228,'CT-2026-1010','Raffmetal铝锭采购合同','销售',330000000.00,'2026-04-10','2027-04-30',NULL,'/qualify/4228.pdf','VALID'),
  (4511,1005,4229,'CT-2026-1011','中东特钢出口合同','销售',280000000.00,'2026-03-18','2027-03-31',NULL,'/qualify/4229.pdf','VALID'),
  (4512,1005,4230,'CT-2026-1012','德国特钢分销合同','销售',210000000.00,'2026-04-22','2027-04-30',NULL,'/qualify/4230.pdf','VALID'),
  (4513,1006,4231,'CT-2026-1013','澳洲水泥出口合同（Boral）','销售',160000000.00,'2026-05-01','2027-05-31',NULL,'/qualify/4231.pdf','VALID'),
  (4514,1006,4232,'CT-2026-1014','迪拜水泥供应合同','销售',120000000.00,'2026-05-10','2027-05-31',NULL,'/qualify/4232.pdf','VALID'),
  (4515,1008,4233,'CT-2026-1015','新加坡灰氢采购协议','销售',190000000.00,'2026-06-01','2027-06-30',NULL,'/qualify/4233.pdf','VALID'),
  (4516,1008,4234,'CT-2026-1016','TAQA氢能长期协议','长期协议',430000000.00,'2026-06-15','2028-06-30',NULL,'/qualify/4234.pdf','VALID'),
  (4517,1010,4235,'CT-2026-1017','美国前驱体供货合同','销售',560000000.00,'2026-02-20','2027-02-28',NULL,'/qualify/4235.pdf','VALID'),
  (4518,1010,4236,'CT-2026-1018','住友钴酸锂采购协议','销售',300000000.00,'2026-03-25','2027-03-31',NULL,'/qualify/4236.pdf','VALID'),
  (4519,1011,4238,'CT-2026-1019','欧盟铝业采购框架','长期协议',390000000.00,'2026-04-05','2028-04-30',NULL,'/qualify/4238.pdf','VALID'),
  (4520,1014,4240,'CT-2026-1020','浦项精煤出口合同','销售',720000000.00,'2026-01-30','2027-12-31',NULL,'/qualify/4240.pdf','VALID');

-- ----------------------------------------------------------------------------
-- 10.10 碳核算任务 / 结果明细 / 核算报告（覆盖出口产品的 CBAM / EU_BATTERY 口径）
-- ----------------------------------------------------------------------------
INSERT INTO `carbon_task` (`id`,`task_no`,`org_id`,`product_id`,`facility_id`,`period_type`,`period`,`method`,`boundary`,`total_co2e`,`co2e_per_unit`,`scope1_co2e`,`scope2_co2e`,`scope3_co2e`,`calc_status`,`calc_log`,`create_by`) VALUES
  (5001,'HT-2026-0001',1001,2002,2103,'MONTH','2026-09','ISO14067','摇篮到大门（含出口德国 62800t 水运）',11442000.000000,184.548400,2900000.000000,4712959.200000,3829040.800000,'CALCULATED','{"steps":["activity_aggregate","factor_map","scope_sum"]}',4),
  (5002,'HT-2026-0002',1001,2002,2103,'MONTH','2026-10','ISO14067','摇篮到大门（含出口韩国 54000t 水运）',12150000.000000,186.923100,3019000.000000,4917694.600000,4213305.400000,'CALCULATED',NULL,4),
  (5003,'HT-2026-0003',1001,2002,2103,'MONTH','2026-11','ISO14067','摇篮到大门（含出口欧盟 48000t 水运）',10800000.000000,184.000000,2750000.000000,4500000.000000,3550000.000000,'SUBMITTED',NULL,4),
  (5004,'HT-2026-0004',1002,2003,2105,'MONTH','2026-09','EU_BATTERY','摇篮到大门（欧盟电池法案，正极材料）',3200000.000000,1208.000000,380000.000000,1650000.000000,1170000.000000,'CALCULATED',NULL,6),
  (5005,'HT-2026-0005',1002,2003,2105,'MONTH','2026-10','EU_BATTERY','摇篮到大门（出口德国 2600t）',2850000.000000,1190.000000,350000.000000,1410000.000000,1090000.000000,'SUBMITTED',NULL,6),
  (5006,'HT-2026-0006',1002,2003,2105,'MONTH','2026-11','ISO14067','摇篮到大门（出口瑞典/美国）',3020000.000000,1215.000000,360000.000000,1520000.000000,1140000.000000,'CALCULATED',NULL,6),
  (5007,'HT-2026-0007',1002,2004,2107,'MONTH','2026-09','PAS2050','摇篮到大门（出口德国 NCM622）',2180000.000000,2319.000000,290000.000000,920000.000000,970000.000000,'CALCULATED',NULL,6),
  (5008,'HT-2026-0008',1002,2004,2107,'MONTH','2026-10','PAS2050','摇篮到大门（出口韩国 NCM622）',1960000.000000,2250.000000,270000.000000,830000.000000,860000.000000,'CALCULATED',NULL,6),
  (5009,'HT-2026-0009',1003,2005,2108,'MONTH','2026-09','CBAM','CBAM 过渡期核算（出口法国 9200t）',7640200.000000,940.000000,4200000.000000,2100000.000000,1340200.000000,'CALCULATED',NULL,8),
  (5010,'HT-2026-0010',1003,2005,2108,'MONTH','2026-10','CBAM','CBAM 过渡期核算（出口德国 16000t）',7200000.000000,938.400000,3980000.000000,1960000.000000,1260000.000000,'SUBMITTED',NULL,8),
  (5011,'HT-2026-0011',1003,2005,2108,'MONTH','2026-11','CBAM','CBAM 过渡期核算（出口越南 5600t）',6980000.000000,936.000000,3860000.000000,1900000.000000,1220000.000000,'CALCULATED',NULL,8),
  (5012,'HT-2026-0012',1004,2007,2111,'MONTH','2026-09','CBAM','CBAM 直接+间接排放（出口德国 10400t）',9600000.000000,914.000000,7800000.000000,1265000.000000,535000.000000,'SUBMITTED',NULL,9),
  (5013,'HT-2026-0013',1004,2007,2111,'MONTH','2026-10','CBAM','CBAM 直接+间接排放（出口意大利 6800t）',10200000.000000,920.000000,8350000.000000,1330000.000000,520000.000000,'CALCULATED',NULL,9),
  (5014,'HT-2026-0014',1004,2007,2111,'MONTH','2026-11','CBAM','CBAM 直接+间接排放（出口德国 12000t）',9850000.000000,912.000000,8020000.000000,1300000.000000,530000.000000,'DRAFT',NULL,9),
  (5015,'HT-2026-0015',1005,2008,2113,'MONTH','2026-09','GHG_PROTOCOL','摇篮到大门（出口中东 3100t）',1840000.000000,638.900000,620000.000000,980000.000000,240000.000000,'CALCULATED',NULL,10),
  (5016,'HT-2026-0016',1005,2008,2113,'MONTH','2026-10','GHG_PROTOCOL','摇篮到大门（出口德国 2800t）',1760000.000000,632.000000,590000.000000,930000.000000,240000.000000,'SUBMITTED',NULL,10),
  (5017,'HT-2026-0017',1006,2009,2115,'MONTH','2026-09','CBAM','CBAM 熟料+电力（出口中东 12800t）',12860000.000000,656.000000,10500000.000000,2200000.000000,160000.000000,'CALCULATED',NULL,11),
  (5018,'HT-2026-0018',1006,2009,2115,'MONTH','2026-10','CBAM','CBAM 熟料+电力（出口澳洲 22000t）',12200000.000000,648.000000,9900000.000000,2150000.000000,150000.000000,'SUBMITTED',NULL,11),
  (5019,'HT-2026-0019',1007,2010,2117,'MONTH','2026-09','GHG_PROTOCOL','发电侧范围一（468900t 原煤）',904977000.000000,1930.000000,904977000.000000,0.000000,0.000000,'CALCULATED',NULL,12),
  (5020,'HT-2026-0020',1007,2010,2117,'MONTH','2026-10','GHG_PROTOCOL','发电侧范围一（482600t 原煤）',931418000.000000,1930.000000,931418000.000000,0.000000,0.000000,'SUBMITTED',NULL,12),
  (5021,'HT-2026-0021',1007,2010,2117,'MONTH','2026-11','GHG_PROTOCOL','发电侧范围一（495100t 原煤）',955543000.000000,1930.000000,955543000.000000,0.000000,0.000000,'CALCULATED',NULL,12),
  (5022,'HT-2026-0022',1008,2011,2118,'MONTH','2026-09','ISO14067','煤气化制氢摇篮到大门',16598000.000000,11066.000000,16598000.000000,0.000000,0.000000,'CALCULATED',NULL,13),
  (5023,'HT-2026-0023',1008,2011,2118,'MONTH','2026-10','ISO14067','煤气化制氢摇篮到大门（含外购电）',18029630.000000,11000.000000,16598000.000000,1197630.000000,234000.000000,'SUBMITTED',NULL,13),
  (5024,'HT-2026-0024',1010,2013,2120,'MONTH','2026-09','EU_BATTERY','NCM811 前驱体摇篮到大门',4488530.600000,2600.000000,0.000000,4109581.800000,378948.800000,'CALCULATED',NULL,14),
  (5025,'HT-2026-0025',1010,2013,2120,'MONTH','2026-10','EU_BATTERY','NCM811 前驱体摇篮到大门（出口美国）',4320000.000000,2550.000000,0.000000,3980000.000000,340000.000000,'SUBMITTED',NULL,14),
  (5026,'HT-2026-0026',1010,2014,2121,'MONTH','2026-09','PAS2050','钴酸锂正极材料摇篮到大门',1210000.000000,2900.000000,0.000000,910000.000000,300000.000000,'CALCULATED',NULL,14),
  (5027,'HT-2026-0027',1011,2015,2122,'MONTH','2026-10','CBAM','CBAM 直接+间接排放（出口欧盟）',26469080.600000,902.400000,3770000.000000,22699080.600000,0.000000,'SUBMITTED',NULL,15),
  (5028,'HT-2026-0028',1013,2017,2123,'MONTH','2026-10','CBAM','CBAM 过渡期核算（出口德国 MAP）',2213463.800000,640.000000,617600.000000,1223863.800000,372000.000000,'SUBMITTED',NULL,16),
  (5029,'HT-2026-0029',1014,2018,2124,'MONTH','2026-10','ISO14067','摇篮到大门（出口韩国 73000t）',7304417.500000,188.000000,3184500.000000,4120417.500000,0.000000,'CALCULATED',NULL,17),
  (5030,'HT-2026-0030',1001,2001,2101,'MONTH','2026-09','GHG_PROTOCOL','原煤开采范围一二核算',5220000.000000,4.350000,0.000000,5220000.000000,0.000000,'CALCULATED',NULL,4),
  (5031,'HT-2026-0031',1002,2003,2105,'MONTH','2026-08','EU_BATTERY','LFP 正极材料补测边界',0.000000,0.000000,0.000000,0.000000,0.000000,'DRAFT',NULL,6),
  (5032,'HT-2026-0032',1003,2005,2108,'MONTH','2026-08','CBAM','DAP 出口补采数据',0.000000,0.000000,0.000000,0.000000,0.000000,'DRAFT',NULL,8),
  (5033,'HT-2026-0033',1004,2007,2111,'MONTH','2026-08','CBAM','原铝锭 EU ETS 模拟',0.000000,0.000000,0.000000,0.000000,0.000000,'CALCULATING',NULL,9),
  (5034,'HT-2026-0034',1005,2008,2113,'MONTH','2026-08','GHG_PROTOCOL','特钢出口中东边界确认',0.000000,0.000000,0.000000,0.000000,0.000000,'DRAFT',NULL,10),
  (5035,'HT-2026-0035',1006,2009,2115,'MONTH','2026-08','CBAM','水泥出口澳洲数据补采',0.000000,0.000000,0.000000,0.000000,0.000000,'CALCULATING',NULL,11),
  (5036,'HT-2026-0036',1008,2011,2118,'MONTH','2026-08','ISO14067','灰氢出口新加坡核算',0.000000,0.000000,0.000000,0.000000,0.000000,'DRAFT',NULL,13),
  (5037,'HT-2026-0037',1010,2013,2120,'MONTH','2026-08','EU_BATTERY','NCM811 出口美国边界确认',0.000000,0.000000,0.000000,0.000000,0.000000,'DRAFT',NULL,14),
  (5038,'HT-2026-0038',1011,2015,2122,'MONTH','2026-09','CBAM','原铝锭欧盟 CBAM 复核',0.000000,0.000000,0.000000,0.000000,0.000000,'CALCULATING',NULL,15),
  (5039,'HT-2026-0039',1013,2017,2123,'MONTH','2026-09','CBAM','MAP 出口东南亚补测',0.000000,0.000000,0.000000,0.000000,0.000000,'DRAFT',NULL,16),
  (5040,'HT-2026-0040',1014,2018,2124,'MONTH','2026-09','ISO14067','出口德国精煤批次核算',0.000000,0.000000,0.000000,0.000000,0.000000,'SUBMITTED',NULL,17);

INSERT INTO `carbon_result_item` (`id`,`task_id`,`item_type`,`item_name`,`quantity`,`unit`,`factor_id`,`factor_value`,`co2e`,`ratio`,`scope`) VALUES
  (5101,5001,'消耗项','电力（外购）',826.400000,'万kWh',6001,5703.000000,4712959.200000,0.4119,'2'),
  (5102,5001,'排放源','出口德国精煤水运',62800.000000,'t',6015,0.012000,2398080.000000,0.2096,'3'),
  (5103,5001,'排放源','干燥窑原煤燃烧',1450.000000,'t',6002,1930.000000,2798500.000000,0.2446,'1'),
  (5104,5002,'消耗项','电力（外购）',862.300000,'万kWh',6001,5703.000000,4917694.600000,0.4047,'2'),
  (5105,5002,'排放源','出口韩国精煤水运',54000.000000,'t',6015,0.012000,1853280.000000,0.1525,'3'),
  (5106,5002,'排放源','干燥窑原煤燃烧',1550.000000,'t',6002,1930.000000,2991500.000000,0.2462,'1'),
  (5107,5003,'消耗项','电力（外购）',789.000000,'万kWh',6001,5703.000000,4499667.000000,0.4166,'2'),
  (5108,5003,'排放源','出口欧盟精煤水运',48000.000000,'t',6015,0.012000,6293376.000000,0.5827,'3'),
  (5109,5003,'排放源','干燥窑原煤燃烧',1400.000000,'t',6002,1930.000000,2702000.000000,0.2502,'1'),
  (5110,5004,'消耗项','电力（外购）',289.000000,'万kWh',6001,5703.000000,1648167.000000,0.5151,'2'),
  (5111,5004,'排放源','碳酸锂上游隐含碳',420.000000,'t',6007,480.000000,201600.000000,0.0630,'3'),
  (5112,5004,'排放源','隧道烧结窑天然气',176.000000,'千m3',6004,2162.000000,380512.000000,0.1189,'1'),
  (5113,5005,'消耗项','电力（外购）',247.000000,'万kWh',6001,5703.000000,1408641.000000,0.4943,'2'),
  (5114,5005,'排放源','正极材料出口水运',2600.000000,'t',6015,0.012000,342488.000000,0.1202,'3'),
  (5115,5005,'排放源','烧结窑天然气',160.000000,'千m3',6004,2162.000000,345920.000000,0.1214,'1'),
  (5116,5006,'消耗项','电力（外购）',266.000000,'万kWh',6001,5703.000000,1516998.000000,0.5023,'2'),
  (5117,5006,'排放源','前驱体合成侧因子',460.000000,'t',6017,360.000000,165600.000000,0.0548,'3'),
  (5118,5006,'排放源','天然气',158.000000,'千m3',6004,2162.000000,341596.000000,0.1131,'1'),
  (5119,5007,'消耗项','电力（外购）',161.000000,'万kWh',6001,5703.000000,918183.000000,0.4212,'2'),
  (5120,5007,'排放源','镍钴原料隐含碳',610.000000,'t',6018,620.000000,378200.000000,0.1735,'3'),
  (5121,5007,'排放源','工艺反应釜排放',190.000000,'t',6009,650.000000,123500.000000,0.0567,'1'),
  (5122,5008,'消耗项','电力（外购）',145.000000,'万kWh',6001,5703.000000,826935.000000,0.4219,'2'),
  (5123,5008,'排放源','出口韩国水运',940.000000,'t',6015,0.012000,29102.000000,0.0148,'3'),
  (5124,5008,'排放源','工艺排放',165.000000,'t',6009,650.000000,107250.000000,0.0547,'1'),
  (5125,5009,'消耗项','原煤（磷铵装置）',340.000000,'t',6002,1930.000000,656200.000000,0.0859,'1'),
  (5126,5009,'消耗项','电力（外购）',368.000000,'万kWh',6001,5703.000000,2098704.000000,0.2747,'2'),
  (5127,5009,'排放源','磷酸上游隐含碳',880.000000,'t',6008,420.000000,369600.000000,0.0484,'3'),
  (5128,5010,'消耗项','原煤（磷铵装置）',360.000000,'t',6002,1930.000000,694800.000000,0.0965,'1'),
  (5129,5010,'消耗项','电力（外购）',344.000000,'万kWh',6001,5703.000000,1961832.000000,0.2725,'2'),
  (5130,5010,'排放源','出口德国水运',16000.000000,'t',6015,0.012000,2150400.000000,0.2987,'3'),
  (5131,5011,'消耗项','原煤',330.000000,'t',6002,1930.000000,636900.000000,0.0912,'1'),
  (5132,5011,'消耗项','电力（外购）',328.000000,'万kWh',6001,5703.000000,1870584.000000,0.2680,'2'),
  (5133,5011,'排放源','出口越南水运',5600.000000,'t',6015,0.012000,112896.000000,0.0162,'3'),
  (5134,5012,'排放源','电解铝工艺排放(阳极效应)',5800.000000,'t',6009,650.000000,3770000.000000,0.3927,'1'),
  (5135,5012,'消耗项','电力（外购）',222.000000,'万kWh',6001,5703.000000,1266066.000000,0.1319,'2'),
  (5136,5012,'排放源','出口德国水运',10400.000000,'t',6015,0.012000,1370304.000000,0.1427,'3'),
  (5137,5013,'排放源','电解铝工艺排放',5900.000000,'t',6009,650.000000,3835000.000000,0.3760,'1'),
  (5138,5013,'消耗项','电力（外购）',233.000000,'万kWh',6001,5703.000000,1328799.000000,0.1303,'2'),
  (5139,5013,'排放源','出口意大利水运',6800.000000,'t',6015,0.012000,913920.000000,0.0896,'3'),
  (5140,5014,'排放源','电解铝工艺排放',5700.000000,'t',6009,650.000000,3705000.000000,0.3761,'1'),
  (5141,5015,'消耗项','电力（外购）',2280.400000,'万kWh',6001,5703.000000,13005121.200000,7.0680,'2'),
  (5142,5015,'消耗项','天然气',510.000000,'千m3',6004,2162.000000,1102620.000000,0.5993,'1'),
  (5143,5015,'排放源','出口中东水运',3100.000000,'t',6015,0.012000,416640.000000,0.2264,'3'),
  (5144,5016,'消耗项','电力（外购）',161.000000,'万kWh',6001,5703.000000,918183.000000,0.5217,'2'),
  (5145,5016,'排放源','电弧炉炼钢',580.000000,'t',6010,420.000000,243600.000000,0.1384,'1'),
  (5146,5016,'排放源','公路运输',72000.000000,'t·km',6013,0.078000,5616.000000,0.0032,'3'),
  (5147,5017,'排放源','熟料烧成(石灰石分解)',62000.000000,'t',6011,530.000000,32860000.000000,2.5546,'1'),
  (5148,5017,'消耗项','原煤',8500.000000,'t',6002,1930.000000,16405000.000000,1.2757,'1'),
  (5149,5017,'消耗项','电力（外购）',386.400000,'万kWh',6001,5703.000000,2203639.200000,0.1713,'2'),
  (5150,5018,'排放源','熟料烧成',58000.000000,'t',6011,530.000000,30740000.000000,2.5197,'1'),
  (5151,5018,'消耗项','原煤',8200.000000,'t',6002,1930.000000,15826000.000000,1.2972,'1'),
  (5152,5018,'消耗项','电力（外购）',370.000000,'万kWh',6001,5703.000000,2110110.000000,0.1730,'2'),
  (5153,5019,'消耗项','原煤(发电)',468900.000000,'t',6002,1930.000000,904977000.000000,1.0000,'1'),
  (5154,5020,'消耗项','原煤(发电)',482600.000000,'t',6002,1930.000000,931418000.000000,1.0000,'1'),
  (5155,5021,'消耗项','原煤(发电)',495100.000000,'t',6002,1930.000000,955543000.000000,1.0000,'1'),
  (5156,5022,'消耗项','气化原煤',8600.000000,'t',6002,1930.000000,16598000.000000,1.0000,'1'),
  (5157,5023,'消耗项','气化原煤',8600.000000,'t',6002,1930.000000,16598000.000000,0.9206,'1'),
  (5158,5023,'消耗项','电力（外购）',210.000000,'万kWh',6001,5703.000000,1197630.000000,0.0664,'2'),
  (5159,5023,'排放源','出口新加坡氢能水运',620.000000,'t',6015,0.012000,137640.000000,0.0076,'3'),
  (5160,5024,'消耗项','电力（外购）',720.600000,'万kWh',6001,5703.000000,4109581.800000,0.9156,'2'),
  (5161,5024,'排放源','镍钴原料隐含碳',610.000000,'t',6018,620.000000,378200.000000,0.0843,'3'),
  (5162,5024,'排放源','公路运输',9600.000000,'t·km',6013,0.078000,748.800000,0.0002,'3'),
  (5163,5025,'消耗项','电力（外购）',692.000000,'万kWh',6001,5703.000000,3946476.000000,0.9134,'2'),
  (5164,5025,'排放源','镍钴原料隐含碳',540.000000,'t',6018,620.000000,334800.000000,0.0775,'3'),
  (5165,5025,'排放源','出口美国水运',820.000000,'t',6015,0.012000,119040.000000,0.0276,'3'),
  (5166,5026,'消耗项','电力（外购）',159.000000,'万kWh',6001,5703.000000,906777.000000,0.7494,'2'),
  (5167,5026,'排放源','钴原料隐含碳',420.000000,'t',6018,620.000000,260400.000000,0.2152,'3'),
  (5168,5026,'排放源','天然气',20.000000,'千m3',6004,2162.000000,43240.000000,0.0357,'1'),
  (5169,5027,'消耗项','电力（外购）',3980.200000,'万kWh',6001,5703.000000,22699080.600000,0.8576,'2'),
  (5170,5027,'排放源','电解铝工艺排放',5800.000000,'t',6009,650.000000,3770000.000000,0.1424,'1'),
  (5171,5028,'消耗项','原煤',320.000000,'t',6002,1930.000000,617600.000000,0.2790,'1'),
  (5172,5028,'消耗项','电力（外购）',214.600000,'万kWh',6001,5703.000000,1223863.800000,0.5529,'2'),
  (5173,5028,'排放源','出口德国水运',8800.000000,'t',6015,0.012000,1151040.000000,0.5201,'3'),
  (5174,5029,'消耗项','原煤',1650.000000,'t',6002,1930.000000,3184500.000000,0.4360,'1'),
  (5175,5029,'消耗项','电力（外购）',722.500000,'万kWh',6001,5703.000000,4120417.500000,0.5641,'2'),
  (5176,5030,'消耗项','电力（外购）',915.000000,'万kWh',6001,5703.000000,5218245.000000,0.9996,'2'),
  (5177,5030,'排放源','井下运输系统',0.300000,'t·km',6013,0.078000,0.023400,0.0000,'3'),
  (5178,5031,'消耗项','电力（外购）',0.000000,'万kWh',6001,5703.000000,0.000000,0.0000,'2'),
  (5179,5032,'消耗项','原煤',0.000000,'t',6002,1930.000000,0.000000,0.0000,'1'),
  (5180,5033,'排放源','电解铝工艺排放',0.000000,'t',6009,650.000000,0.000000,0.0000,'1'),
  (5181,5036,'消耗项','气化原煤',0.000000,'t',6002,1930.000000,0.000000,0.0000,'1'),
  (5182,5037,'消耗项','电力（外购）',0.000000,'万kWh',6001,5703.000000,0.000000,0.0000,'2'),
  (5183,5040,'消耗项','原煤',0.000000,'t',6002,1930.000000,0.000000,0.0000,'1'),
  (5184,5034,'消耗项','电力（外购）',0.000000,'万kWh',6001,5703.000000,0.000000,0.0000,'2'),
  (5185,5035,'排放源','熟料烧成',0.000000,'t',6011,530.000000,0.000000,0.0000,'1'),
  (5186,5038,'消耗项','电力（外购）',0.000000,'万kWh',6001,5703.000000,0.000000,0.0000,'2'),
  (5187,5039,'消耗项','原煤',0.000000,'t',6002,1930.000000,0.000000,0.0000,'1'),
  (5188,5021,'消耗项','柴油',120.000000,'t',6003,3160.000000,379200.000000,0.0004,'1'),
  (5189,5004,'排放源','出口德国水运',2600.000000,'t',6015,0.012000,342670.000000,0.1071,'3'),
  (5190,5006,'排放源','出口美国水运',1200.000000,'t',6015,0.012000,150240.000000,0.0497,'3'),
  (5191,5007,'排放源','出口德国水运',940.000000,'t',6015,0.012000,29102.000000,0.0133,'3'),
  (5192,5009,'排放源','出口法国水运',9200.000000,'t',6015,0.012000,1170240.000000,0.1532,'3'),
  (5193,5012,'消耗项','阳极车间天然气',160.000000,'千m3',6004,2162.000000,345920.000000,0.0360,'1'),
  (5194,5013,'消耗项','阳极车间天然气',155.000000,'千m3',6004,2162.000000,335110.000000,0.0329,'1'),
  (5195,5015,'排放源','电弧炉炼钢',5800.000000,'t',6010,420.000000,2436000.000000,1.3239,'1'),
  (5196,5017,'排放源','出口中东水运',12800.000000,'t',6015,0.012000,1597440.000000,0.1242,'3'),
  (5197,5018,'排放源','出口澳洲水运',22000.000000,'t',6015,0.012000,2851200.000000,0.2337,'3'),
  (5198,5023,'排放源','煤气化制氢工艺排放',1500.000000,'t',6012,9800.000000,14700000.000000,0.8153,'1'),
  (5199,5024,'排放源','前驱体合成侧因子',380.000000,'t',6017,360.000000,136800.000000,0.0305,'3'),
  (5200,5027,'消耗项','氧化铝上游隐含碳',146000.000000,'t',6007,480.000000,0.000000,0.0000,'3');

INSERT INTO `carbon_report` (`id`,`report_no`,`org_id`,`task_id`,`product_id`,`report_name`,`report_type`,`period`,`total_co2e`,`intensity`,`echarts_config`,`report_file_id`,`status`,`hash_value`,`generate_time`,`create_by`) VALUES
  (5301,'BG-2026-0001',1001,5001,2002,'精煤产品碳足迹报告（2026-09，出口德国）','CARBON_FOOTPRINT','2026-09',11442000.000000,184.548400,'{"chart":"bar","byScope":[2900000,4712959,3829041]}',NULL,'PUBLISHED','h7a2c9f0e1b3d4a5f6e7d8c9b0a1f2e3d4c5b6a7f8e9d0c1b2a3f4e5d6c7b8f','2026-09-08 17:30:00',4),
  (5302,'BG-2026-0002',1001,5002,2002,'精煤产品碳足迹报告（2026-10，出口韩国）','CARBON_FOOTPRINT','2026-10',12150000.000000,186.923100,'{"chart":"pie","byScope":[3019000,4917695,4213305]}',NULL,'PUBLISHED','a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f9','2026-10-08 17:30:00',4),
  (5303,'BG-2026-0003',1002,5004,2003,'磷酸铁锂正极材料碳足迹报告（欧盟电池法案）','CARBON_FOOTPRINT','2026-09',3200000.000000,1208.000000,'{"chart":"bar","byScope":[380000,1650000,1170000]}',NULL,'PUBLISHED','b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f901','2026-09-15 18:00:00',6),
  (5304,'BG-2026-0004',1002,5007,2004,'三元前驱体NCM622碳足迹报告（PAS2050）','CARBON_FOOTPRINT','2026-09',2180000.000000,2319.000000,'{"chart":"line","byScope":[290000,920000,970000]}',NULL,'PUBLISHED','c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f9012','2026-09-16 18:00:00',6),
  (5305,'BG-2026-0005',1003,5009,2005,'磷酸二铵CBAM过渡期报告（出口法国）','ANNUAL_GHG','2026-09',7640200.000000,940.000000,'{"chart":"bar","byScope":[4200000,2100000,1340200]}',NULL,'PUBLISHED','d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90123','2026-09-20 18:00:00',8),
  (5306,'BG-2026-0006',1004,5012,2007,'原铝锭CBAM报告（出口德国）','ANNUAL_GHG','2026-09',9600000.000000,914.000000,'{"chart":"bar","byScope":[7800000,1265000,535000]}',NULL,'PUBLISHED','e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f901234','2026-10-05 15:00:00',9),
  (5307,'BG-2026-0007',1005,5015,2008,'优特钢棒材GHG报告（出口中东）','ANNUAL_GHG','2026-09',1840000.000000,638.900000,'{"chart":"line","byScope":[620000,980000,240000]}',NULL,'PUBLISHED','f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f9012345','2026-10-06 10:00:00',10),
  (5308,'BG-2026-0008',1006,5017,2009,'水泥CBAM报告（出口中东）','ANNUAL_GHG','2026-09',12860000.000000,656.000000,'{"chart":"bar","byScope":[10500000,2200000,160000]}',NULL,'PUBLISHED','0718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90123456','2026-10-10 11:00:00',11),
  (5309,'BG-2026-0009',1008,5022,2011,'高纯灰氢碳足迹报告（煤气化制氢）','CARBON_FOOTPRINT','2026-09',16598000.000000,11066.000000,'{"chart":"bar","byScope":[16598000,0,0]}',NULL,'DRAFT',NULL,NULL,13),
  (5310,'BG-2026-0010',1010,5024,2013,'NCM811前驱体碳足迹报告（欧盟电池法案）','CARBON_FOOTPRINT','2026-09',4488530.600000,2600.000000,'{"chart":"bar","byScope":[0,4109582,378949]}',NULL,'PUBLISHED','8293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f901234567','2026-10-12 09:30:00',14),
  (5311,'BG-2026-0011',1011,5027,2015,'遵义铝业原铝锭CBAM报告','ANNUAL_GHG','2026-10',26469080.600000,902.400000,'{"chart":"bar","byScope":[3770000,22699081,0]}',NULL,'PUBLISHED','93a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f9012345678','2026-11-01 10:00:00',15),
  (5312,'BG-2026-0012',1013,5028,2017,'磷酸一铵CBAM报告（出口德国）','ANNUAL_GHG','2026-10',2213463.800000,640.000000,'{"chart":"bar","byScope":[617600,1223864,372000]}',NULL,'PUBLISHED','a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90123456789','2026-11-02 15:00:00',16),
  (5313,'BG-2026-0013',1014,5029,2018,'盘江精煤出口韩国批次碳足迹报告','CARBON_FOOTPRINT','2026-10',7304417.500000,188.000000,'{"chart":"bar","byScope":[3184500,4120418,0]}',NULL,'DRAFT',NULL,NULL,17),
  (5314,'BG-2026-0014',1002,5005,2003,'LFP正极材料季度报告（出口巴斯夫）','CARBON_FOOTPRINT','2026-10',2850000.000000,1190.000000,'{"chart":"bar","byScope":[350000,1410000,1090000]}',NULL,'GENERATING',NULL,NULL,6),
  (5315,'BG-2026-0015',1004,5013,2007,'原铝锭CBAM报告（出口意大利）','ANNUAL_GHG','2026-10',10200000.000000,920.000000,'{"chart":"bar","byScope":[8350000,1330000,520000]}',NULL,'GENERATING',NULL,NULL,9),
  (5316,'BG-2026-0016',1003,5010,2005,'磷酸二铵CBAM报告（出口德国）','ANNUAL_GHG','2026-10',7200000.000000,938.400000,'{"chart":"bar","byScope":[3980000,1960000,1260000]}',NULL,'PUBLISHED','b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f901234567890','2026-10-25 17:00:00',8),
  (5317,'BG-2026-0017',1005,5016,2008,'优特钢棒材GHG报告（出口德国）','ANNUAL_GHG','2026-10',1760000.000000,632.000000,'{"chart":"line","byScope":[590000,930000,240000]}',NULL,'DRAFT',NULL,NULL,10),
  (5318,'BG-2026-0018',1006,5018,2009,'水泥CBAM报告（出口澳洲）','ANNUAL_GHG','2026-10',12200000.000000,648.000000,'{"chart":"bar","byScope":[9900000,2150000,150000]}',NULL,'DRAFT',NULL,NULL,11),
  (5319,'BG-2026-0019',1008,5023,2011,'高纯灰氢碳足迹报告（含外购电）','CARBON_FOOTPRINT','2026-10',18029630.000000,11000.000000,'{"chart":"bar","byScope":[16598000,1197630,234000]}',NULL,'GENERATING',NULL,NULL,13),
  (5320,'BG-2026-0020',1001,5003,2002,'精煤出口欧盟批次碳足迹报告','CARBON_FOOTPRINT','2026-11',10800000.000000,184.000000,'{"chart":"bar","byScope":[2750000,4500000,3550000]}',NULL,'DRAFT',NULL,NULL,4);

-- ----------------------------------------------------------------------------
-- 10.11 出海合规：数据包 / 护照申请 / 第三方核查 / 省厅初审 / 意见书 / 碳护照
--      目标地区：欧盟、美国、德国、韩国、东南亚、中东、澳洲
-- ----------------------------------------------------------------------------
INSERT INTO `data_package` (`id`,`package_no`,`org_id`,`product_id`,`name`,`package_type`,`target_region`,`standard`,`period`,`package_file_id`,`encrypt_flag`,`hash_value`,`status`,`submit_time`,`create_by`) VALUES
  (5401,'DB-2026-0001',1001,2002,'精煤（洗选产品）出海合规数据包（德国）','EPD','德国','ISO14067','2026-09',NULL,1,'1F632C4869991922457BAB3652A9FCF09377121384E39F62466B16F8CD82EF1A','PASSED','2026-11-24 10:00:00',4),
  (5402,'DB-2026-0002',1001,2002,'精煤（洗选产品）出海合规数据包（韩国）','EPD','韩国','ISO14067','2026-10',NULL,1,'E9AD4CC3C938356E2F0D355FF8E0B774A64994410598298E0A09C88E88E70D09','PASSED','2026-11-24 10:00:00',4),
  (5403,'DB-2026-0003',1001,2002,'精煤（洗选产品）出海合规数据包（欧盟）','EPD','欧盟','ISO14067','2026-11',NULL,1,'3DF2A47776697965D1728DF1EDD7D144C41470542CFE96A4A859CE23652CA4F6','RETURNED','2026-11-24 10:00:00',4),
  (5404,'DB-2026-0004',1001,2002,'精煤（洗选产品）出海合规数据包（德国）','EPD','德国','ISO14067','2026-09',NULL,1,'981CC8844D1EF60AD13B9187EC2B8D1C7EA927864C6F5183F6EDA12DE60DEAA8','PASSED','2026-11-24 10:00:00',4),
  (5405,'DB-2026-0005',1001,2002,'精煤（洗选产品）出海合规数据包（欧盟）','EPD','欧盟','PAS2050','2026-10',NULL,1,'60E318FD212138B0CAF85CE673E9706435BBA1344E6259BF662192939971C084','BUILT',NULL,4),
  (5406,'DB-2026-0006',1002,2003,'磷酸铁锂正极材料出海合规数据包（欧盟）','EU_BATTERY','欧盟','ISO14067','2026-11',NULL,1,'B5EA5C1A7E5531DF9A5F1687C824B16C1FB8E3EC35D0BA5D2EC21E3034730551','PASSED','2026-11-24 10:00:00',4),
  (5407,'DB-2026-0007',1002,2003,'磷酸铁锂正极材料出海合规数据包（德国）','EU_BATTERY','德国','ISO14067','2026-09',NULL,1,'BC9AEFF57CE0F59945F11E69BEA9EB46F2B7FC686C2F4EFB2A028EF327E61FFC','PASSED','2026-11-24 10:00:00',4),
  (5408,'DB-2026-0008',1002,2003,'磷酸铁锂正极材料出海合规数据包（美国）','EU_BATTERY','美国','ISO14067','2026-10',NULL,1,'9BE05D2454BC496CD4E541272EDBCB37B33E186A923AC7FE34E4973ABE717B0F','PASSED','2026-11-24 10:00:00',4),
  (5409,'DB-2026-0009',1002,2004,'三元前驱体（NCM622）出海合规数据包（德国）','EPD','德国','PAS2050','2026-11',NULL,1,'87DBE297EA0CBD6AA5FE3E596636C0E238C61CB3C2701DF5259F71A055669B73','PASSED','2026-11-24 10:00:00',4),
  (5410,'DB-2026-0010',1002,2004,'三元前驱体（NCM622）出海合规数据包（韩国）','EPD','韩国','PAS2050','2026-09',NULL,1,'E45300435BB5689F4561132968BC6E0DF41F567E9503164D037038918507BC81','PASSED','2026-11-24 10:00:00',4),
  (5411,'DB-2026-0011',1002,2004,'三元前驱体（NCM622）出海合规数据包（欧盟）','EU_BATTERY','欧盟','ISO14067','2026-10',NULL,1,'234465CDEFF2ECB832BC192602276EEB3125BD4F3D199B85E01B8D24CF787CEE','PASSED','2026-11-24 10:00:00',4),
  (5412,'DB-2026-0012',1003,2005,'磷酸二铵（DAP）出海合规数据包（欧盟）','CBAM','欧盟','CBAM','2026-11',NULL,1,'687B116AD7FDA78CEE0BAAD186BF5BA27E384CAC2D36D8EFD04C66FFE6A92E22','RETURNED','2026-11-24 10:00:00',4),
  (5413,'DB-2026-0013',1003,2005,'磷酸二铵（DAP）出海合规数据包（法国）','CBAM','法国','CBAM','2026-09',NULL,1,'A89604A403B3C3C8E3A7E7AB12D990BDD8DE7A1418DC351DEB18150BDD5D6556','PASSED','2026-11-24 10:00:00',4),
  (5414,'DB-2026-0014',1003,2005,'磷酸二铵（DAP）出海合规数据包（德国）','CBAM','德国','CBAM','2026-10',NULL,1,'BA0691E8457793E206B610AB6F51DE23F2D156830FE3990604C2E28937F5BDFF','PASSED','2026-11-24 10:00:00',4),
  (5415,'DB-2026-0015',1003,2005,'磷酸二铵（DAP）出海合规数据包（东南亚）','CBAM','东南亚','CBAM','2026-11',NULL,1,'52DA0D54B01EFE5CB580C7877B8307094CD5EDFDAF52BC8A65B26B3522D1EA60','PASSED','2026-11-24 10:00:00',4),
  (5416,'DB-2026-0016',1004,2007,'原铝锭出海合规数据包（欧盟）','CBAM','欧盟','CBAM','2026-09',NULL,1,'4DFBEB0AF5DA92A8D6787598971A27054E1865F04BCC3221364A12D943E13FF4','PASSED','2026-11-24 10:00:00',4),
  (5417,'DB-2026-0017',1004,2007,'原铝锭出海合规数据包（德国）','CBAM','德国','CBAM','2026-10',NULL,1,'4320F5F5C4F9497FF6DFF245A68E5779E18E2FCC0B13EC1A7134C39C601D7821','PASSED','2026-11-24 10:00:00',4),
  (5418,'DB-2026-0018',1004,2007,'原铝锭出海合规数据包（意大利）','CBAM','意大利','CBAM','2026-11',NULL,1,'4BA14AEFC21E462158E5BCF56D286CC65382E127B8E93747E468961DDE17B08B','PASSED','2026-11-24 10:00:00',4),
  (5419,'DB-2026-0019',1004,2007,'原铝锭出海合规数据包（荷兰）','CBAM','荷兰','CBAM','2026-09',NULL,1,'F433F1EB73455F02C9404A960D85A0758EEB37E5EAD675A29D23A3AECC273FD6','PASSED','2026-11-24 10:00:00',4),
  (5420,'DB-2026-0020',1005,2008,'优特钢棒材出海合规数据包（中东）','EPD','中东','GHG_PROTOCOL','2026-10',NULL,1,'6DE3154D91413BF0915D8AC5C13C119D9E8202B7AF5679C0FCD310BD4DEE8408','SUBMITTED','2026-11-24 10:00:00',4),
  (5421,'DB-2026-0021',1005,2008,'优特钢棒材出海合规数据包（德国）','EPD','德国','GHG_PROTOCOL','2026-11',NULL,1,'14B69A1FC77F00E53CE8CC7A7F0FED60F515D6FD28D51C321820C79D354401FC','PASSED','2026-11-24 10:00:00',4),
  (5422,'DB-2026-0022',1005,2008,'优特钢棒材出海合规数据包（欧盟）','EPD','欧盟','GHG_PROTOCOL','2026-09',NULL,1,'5C2473AFC9E753E62D2480A0D6A860D2C18DFD42C2571E72B33844FB924E7CB1','PASSED','2026-11-24 10:00:00',4),
  (5423,'DB-2026-0023',1006,2009,'P.O 42.5 水泥出海合规数据包（中东）','CBAM','中东','CBAM','2026-10',NULL,1,'6F2527352E91A481B4CF23D233ED90AB59FC6A5345FA87515C5639E2847F2ADB','PASSED','2026-11-24 10:00:00',4),
  (5424,'DB-2026-0024',1006,2009,'P.O 42.5 水泥出海合规数据包（澳洲）','CBAM','澳洲','CBAM','2026-11',NULL,1,'786D08EA01BA6B8567AD9395EF87597FD03ED8AE2C35340EC61220AB8CACEF5B','PASSED','2026-11-24 10:00:00',4),
  (5425,'DB-2026-0025',1006,2009,'P.O 42.5 水泥出海合规数据包（中东）','CBAM','中东','CBAM','2026-09',NULL,1,'8A9F809DA46BD4A670EBD20D4817DA32AB15DDC3E17177796388BF71ECBC5E62','RETURNED','2026-11-24 10:00:00',4),
  (5426,'DB-2026-0026',1007,2010,'并网火电上网电量出海合规数据包（欧盟）','EPD','欧盟','GHG_PROTOCOL','2026-10',NULL,1,'1BAE6C4BC3DD36376A380CF40E2915C1CFBC7710A328E0543CE858A7B5179577','PASSED','2026-11-24 10:00:00',4),
  (5427,'DB-2026-0027',1007,2010,'并网火电上网电量出海合规数据包（东南亚）','EPD','东南亚','GHG_PROTOCOL','2026-11',NULL,1,'0132957E4D7AD022953F7249A9C68C52CD864F03A332A3A23DB66ADA8D636737','PASSED','2026-11-24 10:00:00',4),
  (5428,'DB-2026-0028',1007,2010,'并网火电上网电量出海合规数据包（德国）','EPD','德国','GHG_PROTOCOL','2026-09',NULL,1,'4713DE3AE4803E8049D90D57CC6526B2AE350E36F76A5ADA457244D2E0346854','PASSED','2026-11-24 10:00:00',4),
  (5429,'DB-2026-0029',1008,2011,'高纯灰氢出海合规数据包（新加坡）','EPD','新加坡','ISO14067','2026-10',NULL,1,'F744F3851302AAE9A4A544DCA692F36B56300C51B972504351920D85DF8040E5','PASSED','2026-11-24 10:00:00',4),
  (5430,'DB-2026-0030',1008,2011,'高纯灰氢出海合规数据包（中东）','EPD','中东','ISO14067','2026-11',NULL,1,'BDCB32395F062F2A060374A6D16763DC982995CDB77662D7411C7FC7106098C8','PASSED','2026-11-24 10:00:00',4),
  (5431,'DB-2026-0031',1008,2011,'高纯灰氢出海合规数据包（东南亚）','EPD','东南亚','ISO14067','2026-09',NULL,1,'CE5D2E7A1F3DD9D773CA711D55CF76B2E0874CBC4A51B15A0E7E911738C1452C','REVIEWING','2026-11-24 10:00:00',4),
  (5432,'DB-2026-0032',1010,2013,'三元前驱体（NCM811）出海合规数据包（美国）','EU_BATTERY','美国','ISO14067','2026-10',NULL,1,'1CF9745A45E48B2A535DA7AF3205249EFEC6744D9558A8168952BAB7F19B6FE8','PASSED','2026-11-24 10:00:00',4),
  (5433,'DB-2026-0033',1010,2013,'三元前驱体（NCM811）出海合规数据包（韩国）','EU_BATTERY','韩国','ISO14067','2026-11',NULL,1,'5F6120F202C95F147DA78951433A56847AAFB45A36CF52AAEDA170E5EA7F5167','PASSED','2026-11-24 10:00:00',4),
  (5434,'DB-2026-0034',1010,2013,'三元前驱体（NCM811）出海合规数据包（德国）','EU_BATTERY','德国','ISO14067','2026-09',NULL,1,'BD04DB7DDEF01B229A867A0F90C1C02363A99E367D041946C97D76018A5E2662','PASSED','2026-11-24 10:00:00',4),
  (5435,'DB-2026-0035',1010,2013,'三元前驱体（NCM811）出海合规数据包（欧盟）','EU_BATTERY','欧盟','ISO14067','2026-10',NULL,1,'B698A67F526374CF90BE4CFC36D8E01B4736B0166C7FC315BD19A586C88F2099','PASSED','2026-11-24 10:00:00',4),
  (5436,'DB-2026-0036',1010,2014,'钴酸锂正极材料出海合规数据包（德国）','EPD','德国','PAS2050','2026-11',NULL,1,'241F6E711D07D173EF5C36BF5DE3B512EE01287048A5C06B67C6AE7BF17119B6','PASSED','2026-11-24 10:00:00',4),
  (5437,'DB-2026-0037',1010,2014,'钴酸锂正极材料出海合规数据包（欧盟）','EPD','欧盟','PAS2050','2026-09',NULL,1,'54D38E1302D2B8E03CEBD60446A247F9C1A2338D5AAC87671ABFCBD1C4201EE2','BUILT',NULL,4),
  (5438,'DB-2026-0038',1002,2003,'磷酸铁锂正极材料出海合规数据包（欧盟）','EU_BATTERY','欧盟','ISO14067','2026-10',NULL,1,'0E16A5D47F9A9C9659CC8934306F0AFCD8313235CA9941D4670FC4131FD32841','PASSED','2026-11-24 10:00:00',4),
  (5439,'DB-2026-0039',1011,2015,'原铝锭出海合规数据包（欧盟）','CBAM','欧盟','CBAM','2026-11',NULL,1,'DBDBE61C3AE06721D944044D8EAB2AB0E6BF1489ED49BB6C2C27633F763F7F0E','PASSED','2026-11-24 10:00:00',4),
  (5440,'DB-2026-0040',1011,2015,'原铝锭出海合规数据包（德国）','CBAM','德国','CBAM','2026-09',NULL,1,'00570080D5F40EFBA05CA76BE11B10D22A3D0761D48BDAD9DC361447A5A44DE5','PASSED','2026-11-24 10:00:00',4),
  (5441,'DB-2026-0041',1001,2002,'精煤（洗选产品）出海合规数据包（欧盟）','EPD','欧盟','ISO14067','2026-10',NULL,1,'94CC60DFAD4E8B5F7AD8150A89FFF667241E98DAD5686D44CEE3A56910A2CD21','PASSED','2026-11-24 10:00:00',4),
  (5442,'DB-2026-0042',1013,2017,'磷酸一铵（MAP）出海合规数据包（德国）','CBAM','德国','CBAM','2026-11',NULL,1,'70EB27AADDD97B31360CFB4D0C7DB0C6237E4D7D1E33057B15E3BBB108E54855','PASSED','2026-11-24 10:00:00',4),
  (5443,'DB-2026-0043',1013,2017,'磷酸一铵（MAP）出海合规数据包（东南亚）','CBAM','东南亚','CBAM','2026-09',NULL,1,'BC92D9C5E33AF63F6F348CDC4955113A9CC6D080B0CEF354FE4057E99CB3CA95','PASSED','2026-11-24 10:00:00',4),
  (5444,'DB-2026-0044',1014,2018,'精煤（洗选产品）出海合规数据包（德国）','EPD','德国','ISO14067','2026-10',NULL,1,'2402E7ED7CC1E437E28059BA1DA853F605F039F8DBD0ECB90C234F54E999A800','RETURNED','2026-11-24 10:00:00',4),
  (5445,'DB-2026-0045',1003,2005,'磷酸二铵（DAP）出海合规数据包（欧盟）','CBAM','欧盟','CBAM','2026-11',NULL,1,'7C34A76265621078E4E362DF1FD334BE314A80BD170F54C513D0542F7E5BCBC5','RETURNED','2026-11-24 10:00:00',4),
  (5446,'DB-2026-0046',1014,2018,'精煤（洗选产品）出海合规数据包（韩国）','EPD','韩国','ISO14067','2026-09',NULL,1,'5161486C43398BA68BDA53CB6056DE862509CE0902FEFB89D65093F267B4A49D','PASSED','2026-11-24 10:00:00',4),
  (5447,'DB-2026-0047',1002,2004,'三元前驱体（NCM622）出海合规数据包（韩国）','EU_BATTERY','韩国','ISO14067','2026-10',NULL,1,'88F7F8EC6853B659FC3A069CDDB8FAC4816D70A62CAC4EE3FCFB3434242F613C','PASSED','2026-11-24 10:00:00',4),
  (5448,'DB-2026-0048',1002,2004,'三元前驱体（NCM622）出海合规数据包（德国）','EU_BATTERY','德国','ISO14067','2026-11',NULL,1,'04D9FC62C93ADA9205F48D35C79AED461F1C93928232ACC56BCC459C60DB2148','PASSED','2026-11-24 10:00:00',4),
  (5449,'DB-2026-0049',1003,2006,'饲料级磷酸氢钙出海合规数据包（东南亚）','CBAM','东南亚','CBAM','2026-09',NULL,1,'09BD134447B941F1B7D02CBAE8832CC3FC3BA4F1B2C887A5EF14419ACC5CB7E5','PASSED','2026-11-24 10:00:00',4),
  (5450,'DB-2026-0050',1003,2006,'饲料级磷酸氢钙出海合规数据包（欧盟）','CBAM','欧盟','CBAM','2026-10',NULL,1,'8CDD0715AF70F6EC7BFFFAA83E938BDDF7B10918A38B924CC1E827B5F206B410','SUBMITTED','2026-11-24 10:00:00',4),
  (5451,'DB-2026-0051',1004,2007,'原铝锭出海合规数据包（德国）','CBAM','德国','CBAM','2026-11',NULL,1,'30096F376594DADC201DAF34B5580A7A6137276029F0CFEC56B17AAD7B9B74F3','PASSED','2026-11-24 10:00:00',4),
  (5452,'DB-2026-0052',1004,2007,'原铝锭出海合规数据包（意大利）','CBAM','意大利','CBAM','2026-09',NULL,1,'1B3E37764FF482FD4B427370735B82A2FC64A0CC0CBAAF86357097051704C2B3','PASSED','2026-11-24 10:00:00',4),
  (5453,'DB-2026-0053',1004,2007,'原铝锭出海合规数据包（荷兰）','CBAM','荷兰','CBAM','2026-10',NULL,1,'A34403F534EC3417162CFAA765B3931A9C86FB25738D0C074DF0CE30449A4E42','PASSED','2026-11-24 10:00:00',4),
  (5454,'DB-2026-0054',1005,2008,'优特钢棒材出海合规数据包（中东）','EPD','中东','GHG_PROTOCOL','2026-11',NULL,1,'9A66F335FE5FD1ED47E141B3A0690701F529C8080AD3F8536CA8698234B84137','PASSED','2026-11-24 10:00:00',4),
  (5455,'DB-2026-0055',1006,2009,'P.O 42.5 水泥出海合规数据包（澳洲）','CBAM','澳洲','CBAM','2026-09',NULL,1,'5FA43A81C450254D33B30DD81526EBEDC125A9B5B8E7903FA110D315455E520A','PASSED','2026-11-24 10:00:00',4),
  (5456,'DB-2026-0056',1006,2009,'P.O 42.5 水泥出海合规数据包（东南亚）','CBAM','东南亚','CBAM','2026-10',NULL,1,'13FA1652CBC4269BAF59AF331BBF986F66F5A068ACA40A543826B0CD0C886CAF','REVIEWING','2026-11-24 10:00:00',4),
  (5457,'DB-2026-0057',1010,2013,'三元前驱体（NCM811）出海合规数据包（美国）','EU_BATTERY','美国','ISO14067','2026-11',NULL,1,'0DB57BE36DC52A48000C490C176BBBD6E1F0C9CF16E733A01F61CD160F635685','PASSED','2026-11-24 10:00:00',4),
  (5458,'DB-2026-0058',1010,2013,'三元前驱体（NCM811）出海合规数据包（欧盟）','EU_BATTERY','欧盟','ISO14067','2026-09',NULL,1,'72ACF8F7EC8F416D7EB09BFE4DD214487CA2360A46DAB91BA2663A53894C82F4','PASSED','2026-11-24 10:00:00',4),
  (5459,'DB-2026-0059',1001,2001,'原煤出海合规数据包（德国）','EPD','德国','ISO14067','2026-10',NULL,1,'0AFA5A8D0A733E9A9A8EE61A1D3C7418809A5B21C9248208E026F88F53861154','PASSED','2026-11-24 10:00:00',4),
  (5460,'DB-2026-0060',1014,2018,'精煤（洗选产品）出海合规数据包（德国）','EPD','德国','ISO14067','2026-11',NULL,1,'61787DE0CE82C5A2828F04BEC2A688CB6D0D945E42DA691AB864993778896C31','BUILT',NULL,4);

INSERT INTO `data_package_item` (`id`,`package_id`,`item_type`,`item_name`,`ref_type`,`ref_id`,`include_flag`) VALUES
  (5501,5401,'ACTIVITY','ACTIVITY明细(1)' ,'carbon_report',NULL,1),
  (5502,5402,'FACTOR','FACTOR明细(2)' ,'carbon_report',NULL,1),
  (5503,5403,'SUPPLY','SUPPLY明细(3)' ,'carbon_report',NULL,1),
  (5504,5404,'CERT','CERT明细(4)' ,'carbon_report',NULL,1),
  (5505,5405,'REPORT','REPORT明细(5)' ,'carbon_report',NULL,1),
  (5506,5406,'ACTIVITY','ACTIVITY明细(6)' ,'carbon_report',NULL,1),
  (5507,5407,'FACTOR','FACTOR明细(7)' ,'carbon_report',NULL,1),
  (5508,5408,'SUPPLY','SUPPLY明细(8)' ,'carbon_report',NULL,1),
  (5509,5409,'CERT','CERT明细(9)' ,'carbon_report',NULL,1),
  (5510,5410,'REPORT','REPORT明细(10)' ,'carbon_report',NULL,1),
  (5511,5411,'ACTIVITY','ACTIVITY明细(11)' ,'carbon_report',NULL,1),
  (5512,5412,'FACTOR','FACTOR明细(12)' ,'carbon_report',NULL,1),
  (5513,5413,'SUPPLY','SUPPLY明细(13)' ,'carbon_report',NULL,1),
  (5514,5414,'CERT','CERT明细(14)' ,'carbon_report',NULL,1),
  (5515,5415,'REPORT','REPORT明细(15)' ,'carbon_report',NULL,1),
  (5516,5416,'ACTIVITY','ACTIVITY明细(16)' ,'carbon_report',NULL,1),
  (5517,5417,'FACTOR','FACTOR明细(17)' ,'carbon_report',NULL,1),
  (5518,5418,'SUPPLY','SUPPLY明细(18)' ,'carbon_report',NULL,1),
  (5519,5419,'CERT','CERT明细(19)' ,'carbon_report',NULL,1),
  (5520,5420,'REPORT','REPORT明细(20)' ,'carbon_report',NULL,1),
  (5521,5421,'ACTIVITY','ACTIVITY明细(21)' ,'carbon_report',NULL,1),
  (5522,5422,'FACTOR','FACTOR明细(22)' ,'carbon_report',NULL,1),
  (5523,5423,'SUPPLY','SUPPLY明细(23)' ,'carbon_report',NULL,1),
  (5524,5424,'CERT','CERT明细(24)' ,'carbon_report',NULL,1),
  (5525,5425,'REPORT','REPORT明细(25)' ,'carbon_report',NULL,1),
  (5526,5426,'ACTIVITY','ACTIVITY明细(26)' ,'carbon_report',NULL,1),
  (5527,5427,'FACTOR','FACTOR明细(27)' ,'carbon_report',NULL,1),
  (5528,5428,'SUPPLY','SUPPLY明细(28)' ,'carbon_report',NULL,1),
  (5529,5429,'CERT','CERT明细(29)' ,'carbon_report',NULL,1),
  (5530,5430,'REPORT','REPORT明细(30)' ,'carbon_report',NULL,1),
  (5531,5431,'ACTIVITY','ACTIVITY明细(31)' ,'carbon_report',NULL,1),
  (5532,5432,'FACTOR','FACTOR明细(32)' ,'carbon_report',NULL,1),
  (5533,5433,'SUPPLY','SUPPLY明细(33)' ,'carbon_report',NULL,1),
  (5534,5434,'CERT','CERT明细(34)' ,'carbon_report',NULL,1),
  (5535,5435,'REPORT','REPORT明细(35)' ,'carbon_report',NULL,1),
  (5536,5436,'ACTIVITY','ACTIVITY明细(36)' ,'carbon_report',NULL,1),
  (5537,5437,'FACTOR','FACTOR明细(37)' ,'carbon_report',NULL,1),
  (5538,5438,'SUPPLY','SUPPLY明细(38)' ,'carbon_report',NULL,1),
  (5539,5439,'CERT','CERT明细(39)' ,'carbon_report',NULL,1),
  (5540,5440,'REPORT','REPORT明细(40)' ,'carbon_report',NULL,1),
  (5541,5441,'ACTIVITY','ACTIVITY明细(41)' ,'carbon_report',NULL,1),
  (5542,5442,'FACTOR','FACTOR明细(42)' ,'carbon_report',NULL,1),
  (5543,5443,'SUPPLY','SUPPLY明细(43)' ,'carbon_report',NULL,1),
  (5544,5444,'CERT','CERT明细(44)' ,'carbon_report',NULL,1),
  (5545,5445,'REPORT','REPORT明细(45)' ,'carbon_report',NULL,1),
  (5546,5446,'ACTIVITY','ACTIVITY明细(46)' ,'carbon_report',NULL,1),
  (5547,5447,'FACTOR','FACTOR明细(47)' ,'carbon_report',NULL,1),
  (5548,5448,'SUPPLY','SUPPLY明细(48)' ,'carbon_report',NULL,1),
  (5549,5449,'CERT','CERT明细(49)' ,'carbon_report',NULL,1),
  (5550,5450,'REPORT','REPORT明细(50)' ,'carbon_report',NULL,1),
  (5551,5451,'ACTIVITY','ACTIVITY明细(51)' ,'carbon_report',NULL,1),
  (5552,5452,'FACTOR','FACTOR明细(52)' ,'carbon_report',NULL,1),
  (5553,5453,'SUPPLY','SUPPLY明细(53)' ,'carbon_report',NULL,1),
  (5554,5454,'CERT','CERT明细(54)' ,'carbon_report',NULL,1),
  (5555,5455,'REPORT','REPORT明细(55)' ,'carbon_report',NULL,1),
  (5556,5456,'ACTIVITY','ACTIVITY明细(56)' ,'carbon_report',NULL,1),
  (5557,5457,'FACTOR','FACTOR明细(57)' ,'carbon_report',NULL,1),
  (5558,5458,'SUPPLY','SUPPLY明细(58)' ,'carbon_report',NULL,1),
  (5559,5459,'CERT','CERT明细(59)' ,'carbon_report',NULL,1),
  (5560,5460,'REPORT','REPORT明细(60)' ,'carbon_report',NULL,1);

INSERT INTO `passport_application` (`id`,`application_no`,`org_id`,`product_id`,`data_package_id`,`apply_type`,`apply_desc`,`status`,`gov_reviewer_id`,`gov_review_time`,`agency_id`,`agency_reviewer_id`,`submit_time`,`issued_time`,`create_by`) VALUES
  (5601,'SQ-2026-0001',1001,2002,5401,'CARBON_FOOTPRINT','精煤（洗选产品）出口德国合规申请（CARBON_FOOTPRINT）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5602,'SQ-2026-0002',1001,2002,5402,'CARBON_FOOTPRINT','精煤（洗选产品）出口韩国合规申请（CARBON_FOOTPRINT）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5603,'SQ-2026-0003',1001,2002,5403,'CARBON_FOOTPRINT','精煤（洗选产品）出口欧盟合规申请（CARBON_FOOTPRINT）','GOV_REJECTED',2,'2026-11-21 14:00:00',NULL,NULL,'2026-11-20 09:30:00',NULL,4),
  (5604,'SQ-2026-0004',1001,2002,5404,'CARBON_FOOTPRINT','精煤（洗选产品）出口德国合规申请（CARBON_FOOTPRINT）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5605,'SQ-2026-0005',1001,2002,5405,'CARBON_FOOTPRINT','精煤（洗选产品）出口欧盟合规申请（CARBON_FOOTPRINT）','DRAFT',NULL,NULL,NULL,NULL,NULL,NULL,4),
  (5606,'SQ-2026-0006',1002,2003,5406,'EU_BATTERY','磷酸铁锂正极材料出口欧盟合规申请（EU_BATTERY）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5607,'SQ-2026-0007',1002,2003,5407,'EU_BATTERY','磷酸铁锂正极材料出口德国合规申请（EU_BATTERY）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5608,'SQ-2026-0008',1002,2003,5408,'EU_BATTERY','磷酸铁锂正极材料出口美国合规申请（EU_BATTERY）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5609,'SQ-2026-0009',1002,2004,5409,'CARBON_FOOTPRINT','三元前驱体（NCM622）出口德国合规申请（CARBON_FOOTPRINT）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5610,'SQ-2026-0010',1002,2004,5410,'CARBON_FOOTPRINT','三元前驱体（NCM622）出口韩国合规申请（CARBON_FOOTPRINT）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5611,'SQ-2026-0011',1002,2004,5411,'EU_BATTERY','三元前驱体（NCM622）出口欧盟合规申请（EU_BATTERY）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5612,'SQ-2026-0012',1003,2005,5412,'CBAM','磷酸二铵（DAP）出口欧盟合规申请（CBAM）','AGENCY_REJECTED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00',NULL,4),
  (5613,'SQ-2026-0013',1003,2005,5413,'CBAM','磷酸二铵（DAP）出口法国合规申请（CBAM）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5614,'SQ-2026-0014',1003,2005,5414,'CBAM','磷酸二铵（DAP）出口德国合规申请（CBAM）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5615,'SQ-2026-0015',1003,2005,5415,'CBAM','磷酸二铵（DAP）出口东南亚合规申请（CBAM）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5616,'SQ-2026-0016',1004,2007,5416,'CBAM','原铝锭出口欧盟合规申请（CBAM）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5617,'SQ-2026-0017',1004,2007,5417,'CBAM','原铝锭出口德国合规申请（CBAM）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5618,'SQ-2026-0018',1004,2007,5418,'CBAM','原铝锭出口意大利合规申请（CBAM）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5619,'SQ-2026-0019',1004,2007,5419,'CBAM','原铝锭出口荷兰合规申请（CBAM）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5620,'SQ-2026-0020',1005,2008,5420,'CARBON_FOOTPRINT','优特钢棒材出口中东合规申请（CARBON_FOOTPRINT）','PENDING_GOV',2,'2026-11-21 14:00:00',NULL,NULL,'2026-11-20 09:30:00',NULL,4),
  (5621,'SQ-2026-0021',1005,2008,5421,'CARBON_FOOTPRINT','优特钢棒材出口德国合规申请（CARBON_FOOTPRINT）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5622,'SQ-2026-0022',1005,2008,5422,'CARBON_FOOTPRINT','优特钢棒材出口欧盟合规申请（CARBON_FOOTPRINT）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5623,'SQ-2026-0023',1006,2009,5423,'CBAM','P.O 42.5 水泥出口中东合规申请（CBAM）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5624,'SQ-2026-0024',1006,2009,5424,'CBAM','P.O 42.5 水泥出口澳洲合规申请（CBAM）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5625,'SQ-2026-0025',1006,2009,5425,'CBAM','P.O 42.5 水泥出口中东合规申请（CBAM）','GOV_REJECTED',2,'2026-11-21 14:00:00',NULL,NULL,'2026-11-20 09:30:00',NULL,4),
  (5626,'SQ-2026-0026',1007,2010,5426,'CARBON_FOOTPRINT','并网火电上网电量出口欧盟合规申请（CARBON_FOOTPRINT）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5627,'SQ-2026-0027',1007,2010,5427,'CARBON_FOOTPRINT','并网火电上网电量出口东南亚合规申请（CARBON_FOOTPRINT）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5628,'SQ-2026-0028',1007,2010,5428,'CARBON_FOOTPRINT','并网火电上网电量出口德国合规申请（CARBON_FOOTPRINT）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5629,'SQ-2026-0029',1008,2011,5429,'CARBON_FOOTPRINT','高纯灰氢出口新加坡合规申请（CARBON_FOOTPRINT）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5630,'SQ-2026-0030',1008,2011,5430,'CARBON_FOOTPRINT','高纯灰氢出口中东合规申请（CARBON_FOOTPRINT）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5631,'SQ-2026-0031',1008,2011,5431,'CARBON_FOOTPRINT','高纯灰氢出口东南亚合规申请（CARBON_FOOTPRINT）','PENDING_AGENCY',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00',NULL,4),
  (5632,'SQ-2026-0032',1010,2013,5432,'EU_BATTERY','三元前驱体（NCM811）出口美国合规申请（EU_BATTERY）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5633,'SQ-2026-0033',1010,2013,5433,'EU_BATTERY','三元前驱体（NCM811）出口韩国合规申请（EU_BATTERY）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5634,'SQ-2026-0034',1010,2013,5434,'EU_BATTERY','三元前驱体（NCM811）出口德国合规申请（EU_BATTERY）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5635,'SQ-2026-0035',1010,2013,5435,'EU_BATTERY','三元前驱体（NCM811）出口欧盟合规申请（EU_BATTERY）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5636,'SQ-2026-0036',1010,2014,5436,'CARBON_FOOTPRINT','钴酸锂正极材料出口德国合规申请（CARBON_FOOTPRINT）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5637,'SQ-2026-0037',1010,2014,5437,'CARBON_FOOTPRINT','钴酸锂正极材料出口欧盟合规申请（CARBON_FOOTPRINT）','DRAFT',NULL,NULL,NULL,NULL,NULL,NULL,4),
  (5638,'SQ-2026-0038',1002,2003,5438,'EU_BATTERY','磷酸铁锂正极材料出口欧盟合规申请（EU_BATTERY）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5639,'SQ-2026-0039',1011,2015,5439,'CBAM','原铝锭出口欧盟合规申请（CBAM）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5640,'SQ-2026-0040',1011,2015,5440,'CBAM','原铝锭出口德国合规申请（CBAM）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5641,'SQ-2026-0041',1001,2002,5441,'CARBON_FOOTPRINT','精煤（洗选产品）出口欧盟合规申请（CARBON_FOOTPRINT）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5642,'SQ-2026-0042',1013,2017,5442,'CBAM','磷酸一铵（MAP）出口德国合规申请（CBAM）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5643,'SQ-2026-0043',1013,2017,5443,'CBAM','磷酸一铵（MAP）出口东南亚合规申请（CBAM）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5644,'SQ-2026-0044',1014,2018,5444,'CARBON_FOOTPRINT','精煤（洗选产品）出口德国合规申请（CARBON_FOOTPRINT）','REJECTED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00',NULL,4),
  (5645,'SQ-2026-0045',1003,2005,5445,'CBAM','磷酸二铵（DAP）出口欧盟合规申请（CBAM）','AGENCY_REJECTED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00',NULL,4),
  (5646,'SQ-2026-0046',1014,2018,5446,'CARBON_FOOTPRINT','精煤（洗选产品）出口韩国合规申请（CARBON_FOOTPRINT）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5647,'SQ-2026-0047',1002,2004,5447,'EU_BATTERY','三元前驱体（NCM622）出口韩国合规申请（EU_BATTERY）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5648,'SQ-2026-0048',1002,2004,5448,'EU_BATTERY','三元前驱体（NCM622）出口德国合规申请（EU_BATTERY）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5649,'SQ-2026-0049',1003,2006,5449,'CBAM','饲料级磷酸氢钙出口东南亚合规申请（CBAM）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5650,'SQ-2026-0050',1003,2006,5450,'CBAM','饲料级磷酸氢钙出口欧盟合规申请（CBAM）','PENDING_GOV',2,'2026-11-21 14:00:00',NULL,NULL,'2026-11-20 09:30:00',NULL,4),
  (5651,'SQ-2026-0051',1004,2007,5451,'CBAM','原铝锭出口德国合规申请（CBAM）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5652,'SQ-2026-0052',1004,2007,5452,'CBAM','原铝锭出口意大利合规申请（CBAM）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5653,'SQ-2026-0053',1004,2007,5453,'CBAM','原铝锭出口荷兰合规申请（CBAM）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5654,'SQ-2026-0054',1005,2008,5454,'CARBON_FOOTPRINT','优特钢棒材出口中东合规申请（CARBON_FOOTPRINT）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5655,'SQ-2026-0055',1006,2009,5455,'CBAM','P.O 42.5 水泥出口澳洲合规申请（CBAM）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5656,'SQ-2026-0056',1006,2009,5456,'CBAM','P.O 42.5 水泥出口东南亚合规申请（CBAM）','PENDING_AGENCY',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00',NULL,4),
  (5657,'SQ-2026-0057',1010,2013,5457,'EU_BATTERY','三元前驱体（NCM811）出口美国合规申请（EU_BATTERY）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5658,'SQ-2026-0058',1010,2013,5458,'EU_BATTERY','三元前驱体（NCM811）出口欧盟合规申请（EU_BATTERY）','ISSUED',2,'2026-11-21 14:00:00',2,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5659,'SQ-2026-0059',1001,2001,5459,'CARBON_FOOTPRINT','原煤出口德国合规申请（CARBON_FOOTPRINT）','ISSUED',2,'2026-11-21 14:00:00',3,3,'2026-11-20 09:30:00','2026-11-25 16:00:00',4),
  (5660,'SQ-2026-0060',1014,2018,5460,'CARBON_FOOTPRINT','精煤（洗选产品）出口德国合规申请（CARBON_FOOTPRINT）','DRAFT',NULL,NULL,NULL,NULL,NULL,NULL,4);

INSERT INTO `agency_review` (`id`,`review_no`,`application_id`,`package_id`,`agency_id`,`reviewer_id`,`standard`,`conclusion`,`score`,`checklist_json`,`review_comment`,`status`,`review_time`) VALUES
  (5701,'AR-2026-0001',5601,5401,3,3,'ISO14067','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5702,'AR-2026-0002',5602,5402,2,3,'ISO14067','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5703,'AR-2026-0003',5604,5404,2,3,'ISO14067','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5704,'AR-2026-0004',5606,5406,2,3,'EU_BATTERY','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5705,'AR-2026-0005',5607,5407,3,3,'EU_BATTERY','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5706,'AR-2026-0006',5608,5408,2,3,'EU_BATTERY','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5707,'AR-2026-0007',5609,5409,3,3,'ISO14067','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5708,'AR-2026-0008',5610,5410,2,3,'ISO14067','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5709,'AR-2026-0009',5611,5411,3,3,'EU_BATTERY','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5710,'AR-2026-0010',5612,5412,2,3,'CBAM','FAIL',61.00,'{"boundary":70,"activity":55,"factor":62}','部分运输里程凭证缺失，活动数据证据链不完整，需退回整改。','DONE','2026-11-23 15:00:00'),
  (5711,'AR-2026-0011',5613,5413,3,3,'CBAM','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5712,'AR-2026-0012',5614,5414,2,3,'CBAM','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5713,'AR-2026-0013',5615,5415,3,3,'CBAM','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5714,'AR-2026-0014',5616,5416,2,3,'CBAM','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5715,'AR-2026-0015',5617,5417,3,3,'CBAM','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5716,'AR-2026-0016',5618,5418,2,3,'CBAM','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5717,'AR-2026-0017',5619,5419,3,3,'CBAM','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5718,'AR-2026-0018',5621,5421,3,3,'ISO14067','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5719,'AR-2026-0019',5622,5422,2,3,'ISO14067','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5720,'AR-2026-0020',5623,5423,3,3,'CBAM','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5721,'AR-2026-0021',5624,5424,2,3,'CBAM','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5722,'AR-2026-0022',5626,5426,2,3,'ISO14067','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5723,'AR-2026-0023',5627,5427,3,3,'ISO14067','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5724,'AR-2026-0024',5628,5428,2,3,'ISO14067','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5725,'AR-2026-0025',5629,5429,3,3,'ISO14067','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5726,'AR-2026-0026',5630,5430,2,3,'ISO14067','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5727,'AR-2026-0027',5631,5431,3,3,'ISO14067','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5728,'AR-2026-0028',5632,5432,2,3,'EU_BATTERY','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5729,'AR-2026-0029',5633,5433,3,3,'EU_BATTERY','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00'),
  (5730,'AR-2026-0030',5634,5434,2,3,'EU_BATTERY','PASS',92.50,'{"boundary":95,"activity":92,"factor":88}','边界清晰，活动数据链路完整，核算结果可复核。','DONE','2026-11-23 15:00:00');

INSERT INTO `gov_review_task` (`id`,`task_no`,`data_type`,`source_org_id`,`source_biz_id`,`status`,`rule_hits`,`anomaly_count`,`reviewer_id`,`review_comment`,`review_time`) VALUES
  (5801,'GS-2026-0001','APPLICATION',1001,5601,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5802,'GS-2026-0002','APPLICATION',1001,5602,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5803,'GS-2026-0003','APPLICATION',1001,5603,'REJECT','["activity_spike","factor_mismatch"]',2,2,'波动超阈值，请重新确认活动数据。','2026-11-21 15:30:00'),
  (5804,'GS-2026-0004','APPLICATION',1001,5604,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5805,'GS-2026-0005','APPLICATION',1001,5605,'PENDING','[]',0,2,NULL,NULL),
  (5806,'GS-2026-0006','APPLICATION',1002,5606,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5807,'GS-2026-0007','APPLICATION',1002,5607,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5808,'GS-2026-0008','APPLICATION',1002,5608,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5809,'GS-2026-0009','APPLICATION',1002,5609,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5810,'GS-2026-0010','APPLICATION',1002,5610,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5811,'GS-2026-0011','APPLICATION',1002,5611,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5812,'GS-2026-0012','APPLICATION',1003,5612,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5813,'GS-2026-0013','APPLICATION',1003,5613,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5814,'GS-2026-0014','APPLICATION',1003,5614,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5815,'GS-2026-0015','APPLICATION',1003,5615,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5816,'GS-2026-0016','APPLICATION',1004,5616,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5817,'GS-2026-0017','APPLICATION',1004,5617,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5818,'GS-2026-0018','APPLICATION',1004,5618,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5819,'GS-2026-0019','APPLICATION',1004,5619,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5820,'GS-2026-0020','APPLICATION',1005,5620,'PENDING','["activity_spike","factor_mismatch"]',1,2,NULL,NULL),
  (5821,'GS-2026-0021','APPLICATION',1005,5621,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5822,'GS-2026-0022','APPLICATION',1005,5622,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5823,'GS-2026-0023','APPLICATION',1006,5623,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5824,'GS-2026-0024','APPLICATION',1006,5624,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5825,'GS-2026-0025','APPLICATION',1006,5625,'REJECT','["activity_spike","factor_mismatch"]',2,2,'波动超阈值，请重新确认活动数据。','2026-11-21 15:30:00'),
  (5826,'GS-2026-0026','APPLICATION',1007,5626,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5827,'GS-2026-0027','APPLICATION',1007,5627,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5828,'GS-2026-0028','APPLICATION',1007,5628,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5829,'GS-2026-0029','APPLICATION',1008,5629,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5830,'GS-2026-0030','APPLICATION',1008,5630,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5831,'GS-2026-0031','APPLICATION',1008,5631,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5832,'GS-2026-0032','APPLICATION',1010,5632,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5833,'GS-2026-0033','APPLICATION',1010,5633,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5834,'GS-2026-0034','APPLICATION',1010,5634,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5835,'GS-2026-0035','APPLICATION',1010,5635,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5836,'GS-2026-0036','APPLICATION',1010,5636,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5837,'GS-2026-0037','APPLICATION',1010,5637,'PENDING','[]',0,2,NULL,NULL),
  (5838,'GS-2026-0038','APPLICATION',1002,5638,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5839,'GS-2026-0039','APPLICATION',1011,5639,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00'),
  (5840,'GS-2026-0040','APPLICATION',1011,5640,'AUTO_PASS','[]',0,2,NULL,'2026-11-21 15:30:00');

INSERT INTO `gov_approval_letter` (`id`,`letter_no`,`application_id`,`review_task_id`,`org_id`,`content`,`stamped_file_id`,`seal_url`,`stamp_by`,`stamp_time`,`hash_value`) VALUES
  (5901,'GL-2026-0001',5601,5801,1001,'经贵州省生态环境厅智能初审，精煤（洗选产品）出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','5EDFD3F44880BADF6C41C0FCB11546674DE4677D962DF5E71A5CC38F367FEC92'),
  (5902,'GL-2026-0002',5602,5802,1001,'经贵州省生态环境厅智能初审，精煤（洗选产品）出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','F0C4340A518AF0396324CD79D680D1E2294D9252FD2E0B0AB4619201A1C1ADDB'),
  (5903,'GL-2026-0003',5604,5804,1001,'经贵州省生态环境厅智能初审，精煤（洗选产品）出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','4F7D57E8F2469ADA108557A4D6C9F13E4BF4F134DCE753D15327950F2429B778'),
  (5904,'GL-2026-0004',5606,5806,1002,'经贵州省生态环境厅智能初审，磷酸铁锂正极材料出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','E2A31DDE87C8B05455E8CC406CD7D1A32F4C1FB8C8962E0AC8C35D9006A43339'),
  (5905,'GL-2026-0005',5607,5807,1002,'经贵州省生态环境厅智能初审，磷酸铁锂正极材料出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','C1266FBCE78CC85ABD6647417B8CA4BCC7A323A648E9D5A1F13E1BBBC81950A4'),
  (5906,'GL-2026-0006',5608,5808,1002,'经贵州省生态环境厅智能初审，磷酸铁锂正极材料出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','26C3C346673455B5831C26A986B4F3608C25E5257A4D38E243F0F06627F43EAE'),
  (5907,'GL-2026-0007',5609,5809,1002,'经贵州省生态环境厅智能初审，三元前驱体（NCM622）出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','4469DEFDEE1BE2879B03E4F2A1CDB41AF0E732F75EECA359E6EEAA0FD7316DBF'),
  (5908,'GL-2026-0008',5610,5810,1002,'经贵州省生态环境厅智能初审，三元前驱体（NCM622）出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','B5F24D935E774807E28E2CC96B3575289AA7979D5858318BBA5CF516A0C536A7'),
  (5909,'GL-2026-0009',5611,5811,1002,'经贵州省生态环境厅智能初审，三元前驱体（NCM622）出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','30E1374960E768CD53A7F3E9533BDCB9F4E2DAF33DEE7A964C6EAFF98A69AC54'),
  (5910,'GL-2026-0010',5613,5813,1003,'经贵州省生态环境厅智能初审，磷酸二铵（DAP）出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','8762E9E80D7CC6643A580161F66A1BC18344B17113DE91A5091065F54CCD946E'),
  (5911,'GL-2026-0011',5614,5814,1003,'经贵州省生态环境厅智能初审，磷酸二铵（DAP）出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','674EFBF789C8D873B435271D647A19D9A414F8203B872F239FF98BFEC0FF9799'),
  (5912,'GL-2026-0012',5615,5815,1003,'经贵州省生态环境厅智能初审，磷酸二铵（DAP）出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','3B6C2BBEF267E0062DA1B3019735CF2AF9E019991079DCB3AFDF84246E1F000C'),
  (5913,'GL-2026-0013',5616,5816,1004,'经贵州省生态环境厅智能初审，原铝锭出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','11EF798A5E77AA55599F264F317EA0D2EC5660F6814EBB26891E60F0B27784F8'),
  (5914,'GL-2026-0014',5617,5817,1004,'经贵州省生态环境厅智能初审，原铝锭出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','A6A9CCE6D682D32212C46D87EBB99667505E6173D19A4E55E467D13993ADB3ED'),
  (5915,'GL-2026-0015',5618,5818,1004,'经贵州省生态环境厅智能初审，原铝锭出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','A33CA13E4B359AA9B15D9D46043F1825DDF12F027C1422A5BECEC32223A93B64'),
  (5916,'GL-2026-0016',5619,5819,1004,'经贵州省生态环境厅智能初审，原铝锭出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','B8534601D6A7D5B7CFBC8ED4379E72FF4106FF79B371F4415E6444F942E9F05B'),
  (5917,'GL-2026-0017',5621,5821,1005,'经贵州省生态环境厅智能初审，优特钢棒材出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','ADCBF998FAC4B389EEFA2245149FAFA62D0FF446C9F05CC302B22B1B3A23546C'),
  (5918,'GL-2026-0018',5622,5822,1005,'经贵州省生态环境厅智能初审，优特钢棒材出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','9529451BCB26AC80ECFEB9D05520C432DD0A7AF7EE916992EEB82F6D3FBB145C'),
  (5919,'GL-2026-0019',5623,5823,1006,'经贵州省生态环境厅智能初审，P.O 42.5 水泥出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','9DB249BC3339C238BDDBB46192AD842BC6B10466091969FF0A3A9E66F5B1B61A'),
  (5920,'GL-2026-0020',5624,5824,1006,'经贵州省生态环境厅智能初审，P.O 42.5 水泥出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。',NULL,'/seal/gz_epb.png',2,'2026-11-21 16:00:00','7B3D18BC39529ADB9C56947E425C69E6665588B697EA87AE03258839CDE1DBD5');

INSERT INTO `carbon_passport` (`id`,`passport_no`,`application_id`,`org_id`,`product_id`,`product_name`,`standard`,`total_co2e`,`intensity`,`valid_from`,`valid_to`,`verify_token`,`qr_img_file_id`,`passport_file_id`,`seal_img_url`,`signer_name`,`hash_value`,`status`,`issue_time`) VALUES
  (6001,'QN-PP-2026-0001',5601,1001,2002,'精煤（洗选产品）','ISO 14067',3700000.000000,185.000000,'2026-11-25','2028-11-24','QNVT000001X7',NULL,NULL,'/seal/qnct_epb.png','张涛','67031D2A733361996A4DC463C2BE3594D149BBB72FE91F11C1755CB09242AE01','VALID','2026-11-25 17:00:00'),
  (6002,'QN-PP-2026-0002',5602,1001,2002,'精煤（洗选产品）','ISO 14067',3700000.000000,185.000000,'2026-11-25','2028-11-24','QNVT000002X7',NULL,NULL,'/seal/qnct_epb.png','张涛','9741E9E09E3B45B233B35F03207CF2834F82CDC16376FDF7C0CA6D4F31C438DA','VALID','2026-11-25 17:00:00'),
  (6003,'QN-PP-2026-0004',5604,1001,2002,'精煤（洗选产品）','ISO 14067',3700000.000000,185.000000,'2026-11-25','2028-11-24','QNVT000004X7',NULL,NULL,'/seal/qnct_epb.png','张涛','F75FD7870258D502E9CBC9783A6926E470486A4F77E2CC68ECD9270AF6943679','VALID','2026-11-25 17:00:00'),
  (6004,'QN-PP-2026-0006',5606,1002,2003,'磷酸铁锂正极材料','欧盟新电池法案',24160000.000000,1208.000000,'2026-11-25','2028-11-24','QNVT000006X7',NULL,NULL,'/seal/qnct_epb.png','张涛','F9025923743C4CC633E5ABF95AF11234F2B7CCCC9AC1417911260E031033755A','VALID','2026-11-25 17:00:00'),
  (6005,'QN-PP-2026-0007',5607,1002,2003,'磷酸铁锂正极材料','欧盟新电池法案',24160000.000000,1208.000000,'2026-11-25','2028-11-24','QNVT000007X7',NULL,NULL,'/seal/qnct_epb.png','张涛','A312AD9D7B8E58CB59C783946AC5DDA7E948A909BB69C9A5D8CC97D6B58F7A7A','VALID','2026-11-25 17:00:00'),
  (6006,'QN-PP-2026-0008',5608,1002,2003,'磷酸铁锂正极材料','欧盟新电池法案',24160000.000000,1208.000000,'2026-11-25','2028-11-24','QNVT000008X7',NULL,NULL,'/seal/qnct_epb.png','张涛','4B0C02E65A42D945F6415CD6920F00808341A76BDEFA3CED874073540841150B','VALID','2026-11-25 17:00:00'),
  (6007,'QN-PP-2026-0009',5609,1002,2004,'三元前驱体（NCM622）','ISO 14067',46000000.000000,2300.000000,'2026-11-25','2028-11-24','QNVT000009X7',NULL,NULL,'/seal/qnct_epb.png','张涛','5E3582425D9DA099B8BBF50DA0A5343DB8E309947FC181786DB302AA7E338558','VALID','2026-11-25 17:00:00'),
  (6008,'QN-PP-2026-0010',5610,1002,2004,'三元前驱体（NCM622）','ISO 14067',46000000.000000,2300.000000,'2026-11-25','2028-11-24','QNVT000010X7',NULL,NULL,'/seal/qnct_epb.png','张涛','8D9533BB799FC73A5F6AC2BCE1643D24D87A6591494A179627BEAEF55B23E2C9','VALID','2026-11-25 17:00:00'),
  (6009,'QN-PP-2026-0011',5611,1002,2004,'三元前驱体（NCM622）','欧盟新电池法案',46000000.000000,2300.000000,'2026-11-25','2028-11-24','QNVT000011X7',NULL,NULL,'/seal/qnct_epb.png','张涛','05C4893D55BBE84018722E489CF3B6A998311521CAA7A3172FCB4853F9EBD96B','VALID','2026-11-25 17:00:00'),
  (6010,'QN-PP-2026-0013',5613,1003,2005,'磷酸二铵（DAP）','CBAM 过渡期规则',18800000.000000,940.000000,'2026-11-25','2028-11-24','QNVT000013X7',NULL,NULL,'/seal/qnct_epb.png','张涛','858B0FF8E15E2A98C632CC3AE34A613C77881FDAF2495CF1CA5054D2E7E3DE76','VALID','2026-11-25 17:00:00'),
  (6011,'QN-PP-2026-0014',5614,1003,2005,'磷酸二铵（DAP）','CBAM 过渡期规则',18800000.000000,940.000000,'2026-11-25','2028-11-24','QNVT000014X7',NULL,NULL,'/seal/qnct_epb.png','张涛','2B3B6864F985A3F40F0C7303FC9A308E99DD30A81868AF50AFE0C63365B42FA7','VALID','2026-11-25 17:00:00'),
  (6012,'QN-PP-2026-0015',5615,1003,2005,'磷酸二铵（DAP）','CBAM 过渡期规则',18800000.000000,940.000000,'2026-11-25','2028-11-24','QNVT000015X7',NULL,NULL,'/seal/qnct_epb.png','张涛','5AC954B16F5EA656C4E97DDA8632AD619D6DF6A0BC22D3FC20441A79DAE57409','VALID','2026-11-25 17:00:00'),
  (6013,'QN-PP-2026-0016',5616,1004,2007,'原铝锭','CBAM 过渡期规则',18300000.000000,915.000000,'2026-11-25','2028-11-24','QNVT000016X7',NULL,NULL,'/seal/qnct_epb.png','张涛','ECB894566365D6C181E00383374A66983596AC0B3144503E00FCBF186349F514','VALID','2026-11-25 17:00:00'),
  (6014,'QN-PP-2026-0017',5617,1004,2007,'原铝锭','CBAM 过渡期规则',18300000.000000,915.000000,'2026-11-25','2028-11-24','QNVT000017X7',NULL,NULL,'/seal/qnct_epb.png','张涛','05302683038CC849767D7D497F688A19A864AFFF6372520D56B73B1FD40BAA52','VALID','2026-11-25 17:00:00'),
  (6015,'QN-PP-2026-0018',5618,1004,2007,'原铝锭','CBAM 过渡期规则',18300000.000000,915.000000,'2026-11-25','2028-11-24','QNVT000018X7',NULL,NULL,'/seal/qnct_epb.png','张涛','992D1EE799F2624BDC6BED52FB3FCABB640BC16F371A41C923AE2DFFF61D2772','VALID','2026-11-25 17:00:00'),
  (6016,'QN-PP-2026-0019',5619,1004,2007,'原铝锭','CBAM 过渡期规则',18300000.000000,915.000000,'2026-11-25','2028-11-24','QNVT000019X7',NULL,NULL,'/seal/qnct_epb.png','张涛','824D7621468D28B2AAAF663EA934CDDFE86AF2E344B91559D122C0D4FEC89225','VALID','2026-11-25 17:00:00'),
  (6017,'QN-PP-2026-0021',5621,1005,2008,'优特钢棒材','ISO 14067',12700000.000000,635.000000,'2026-11-25','2028-11-24','QNVT000021X7',NULL,NULL,'/seal/qnct_epb.png','张涛','4D0950D56EC244248C130D5F62025531AAF79DC866E1F1FCB355904CC57C2837','VALID','2026-11-25 17:00:00'),
  (6018,'QN-PP-2026-0022',5622,1005,2008,'优特钢棒材','ISO 14067',12700000.000000,635.000000,'2026-11-25','2028-11-24','QNVT000022X7',NULL,NULL,'/seal/qnct_epb.png','张涛','A6A8F239730BE898D8BF33992570A3CE888DDEBB8E4C789D8043A85954AE778A','VALID','2026-11-25 17:00:00'),
  (6019,'QN-PP-2026-0023',5623,1006,2009,'P.O 42.5 水泥','CBAM 过渡期规则',13000000.000000,650.000000,'2026-11-25','2028-11-24','QNVT000023X7',NULL,NULL,'/seal/qnct_epb.png','张涛','8139930DD753A38410C9F3621E21FCB8295121A3436C395FCEF8501CAC7009ED','VALID','2026-11-25 17:00:00'),
  (6020,'QN-PP-2026-0024',5624,1006,2009,'P.O 42.5 水泥','CBAM 过渡期规则',13000000.000000,650.000000,'2026-11-25','2028-11-24','QNVT000024X7',NULL,NULL,'/seal/qnct_epb.png','张涛','1E1CE3DA87F195BF0DF6B08CA876A0F65CA69C98EBD8ADF2031B4617E01518E9','VALID','2026-11-25 17:00:00'),
  (6021,'QN-PP-2026-0026',5626,1007,2010,'并网火电上网电量','ISO 14067',38600000.000000,1930.000000,'2026-11-25','2028-11-24','QNVT000026X7',NULL,NULL,'/seal/qnct_epb.png','张涛','D7A54DE5E110D9D601D5AB9AEDDE7396D76497D87630D9B0CA3A4A2ECFB98FD6','VALID','2026-11-25 17:00:00'),
  (6022,'QN-PP-2026-0027',5627,1007,2010,'并网火电上网电量','ISO 14067',38600000.000000,1930.000000,'2026-11-25','2028-11-24','QNVT000027X7',NULL,NULL,'/seal/qnct_epb.png','张涛','E1C622DA55736E63FBDB0FFADB012D6F5E5F4784B848674BF3BA9A5A8E35F9AA','VALID','2026-11-25 17:00:00'),
  (6023,'QN-PP-2026-0028',5628,1007,2010,'并网火电上网电量','ISO 14067',38600000.000000,1930.000000,'2026-11-25','2028-11-24','QNVT000028X7',NULL,NULL,'/seal/qnct_epb.png','张涛','BAF5E21E18136927B70301A1E50DAB8CFA43D76028AC16743DC39CC86FAB4A7C','VALID','2026-11-25 17:00:00'),
  (6024,'QN-PP-2026-0029',5629,1008,2011,'高纯灰氢','ISO 14067',220000000.000000,11000.000000,'2026-11-25','2028-11-24','QNVT000029X7',NULL,NULL,'/seal/qnct_epb.png','张涛','291F2D36066A6A2D362040014A03C2C9AF2882E654E38ABDD1E5F7C85157675F','VALID','2026-11-25 17:00:00'),
  (6025,'QN-PP-2026-0030',5630,1008,2011,'高纯灰氢','ISO 14067',220000000.000000,11000.000000,'2026-11-25','2028-11-24','QNVT000030X7',NULL,NULL,'/seal/qnct_epb.png','张涛','E4F5C4F119E7A082A2C8181D0DF29ED05AC63E4832368E9519B8C8E6E18C74BD','VALID','2026-11-25 17:00:00'),
  (6026,'QN-PP-2026-0032',5632,1010,2013,'三元前驱体（NCM811）','欧盟新电池法案',52000000.000000,2600.000000,'2026-11-25','2028-11-24','QNVT000032X7',NULL,NULL,'/seal/qnct_epb.png','张涛','6C8FEF046D9527125645865887E7F45A2B630E67D0AE261C2D82FDCF2151DCB2','VALID','2026-11-25 17:00:00'),
  (6027,'QN-PP-2026-0033',5633,1010,2013,'三元前驱体（NCM811）','欧盟新电池法案',52000000.000000,2600.000000,'2026-11-25','2028-11-24','QNVT000033X7',NULL,NULL,'/seal/qnct_epb.png','张涛','57547907082E5AAC8EBBBE3525E80631DCE087DD49711F251DD12BE90F60D01E','VALID','2026-11-25 17:00:00'),
  (6028,'QN-PP-2026-0034',5634,1010,2013,'三元前驱体（NCM811）','欧盟新电池法案',52000000.000000,2600.000000,'2026-11-25','2028-11-24','QNVT000034X7',NULL,NULL,'/seal/qnct_epb.png','张涛','A4B7DA207783B733D6204AA52164DDAC6CA3EE509E16D00043E672B4D5E12D54','VALID','2026-11-25 17:00:00'),
  (6029,'QN-PP-2026-0035',5635,1010,2013,'三元前驱体（NCM811）','欧盟新电池法案',52000000.000000,2600.000000,'2026-11-25','2028-11-24','QNVT000035X7',NULL,NULL,'/seal/qnct_epb.png','张涛','A49144E71B41E433B3626058BB44FB75DA9F9632B8D58EA700DC0A280F5A382A','VALID','2026-11-25 17:00:00'),
  (6030,'QN-PP-2026-0036',5636,1010,2014,'钴酸锂正极材料','ISO 14067',58000000.000000,2900.000000,'2026-11-25','2028-11-24','QNVT000036X7',NULL,NULL,'/seal/qnct_epb.png','张涛','B98DEEC694864F8D3071A0C587B353449B2EF7D43FDDC2E42C155AC26F15FEAE','VALID','2026-11-25 17:00:00'),
  (6031,'QN-PP-2026-0038',5638,1002,2003,'磷酸铁锂正极材料','欧盟新电池法案',1286400.000000,1208.000000,'2026-11-25','2028-11-24','QNVT000038X7',NULL,NULL,'/seal/qnct_epb.png','张涛','296F32887CDC78DC229066B4D512046E89358A51976656472C83E14E3D0107A1','VALID','2026-11-25 17:00:00'),
  (6032,'QN-PP-2026-0039',5639,1011,2015,'原铝锭','CBAM 过渡期规则',18000000.000000,900.000000,'2026-11-25','2028-11-24','QNVT000039X7',NULL,NULL,'/seal/qnct_epb.png','张涛','5C5B3DC7790F731E90C96708606C5690E5871AB49DECA88DF76A545EE5B88C9C','VALID','2026-11-25 17:00:00'),
  (6033,'QN-PP-2026-0040',5640,1011,2015,'原铝锭','CBAM 过渡期规则',18000000.000000,900.000000,'2026-11-25','2028-11-24','QNVT000040X7',NULL,NULL,'/seal/qnct_epb.png','张涛','6BC3CFE9645A5875028B0EC92E2041710C80B0E63310EA2041E82FCF2CCD42E4','VALID','2026-11-25 17:00:00'),
  (6034,'QN-PP-2026-0041',5641,1001,2002,'精煤（洗选产品）','ISO 14067',3842750.000000,184.200000,'2026-11-25','2028-11-24','QNVT000041X7',NULL,NULL,'/seal/qnct_epb.png','张涛','F4EF744E93D9A659C251D08B6FBA8231FE1AB973E746352D4CB5044555B0430E','VALID','2026-11-25 17:00:00'),
  (6035,'QN-PP-2026-0042',5642,1013,2017,'磷酸一铵（MAP）','CBAM 过渡期规则',12800000.000000,640.000000,'2026-11-25','2028-11-24','QNVT000042X7',NULL,NULL,'/seal/qnct_epb.png','张涛','367A795137DF527C90DF9518EC31F479CC814BEBFCC285A65F8BD216C76D6CA0','VALID','2026-11-25 17:00:00'),
  (6036,'QN-PP-2026-0043',5643,1013,2017,'磷酸一铵（MAP）','CBAM 过渡期规则',12800000.000000,640.000000,'2026-11-25','2028-11-24','QNVT000043X7',NULL,NULL,'/seal/qnct_epb.png','张涛','9F14859CE1FA763C6083D4C5AC127FF0ECE98F5BBFFA0919246EB6AFA45376E0','VALID','2026-11-25 17:00:00'),
  (6037,'QN-PP-2026-0046',5646,1014,2018,'精煤（洗选产品）','ISO 14067',3760000.000000,188.000000,'2026-11-25','2028-11-24','QNVT000046X7',NULL,NULL,'/seal/qnct_epb.png','张涛','73E184046B8F1D3879D25F9D07F7AF2B3499CC1C1EA008A829CBE57818336E59','VALID','2026-11-25 17:00:00'),
  (6038,'QN-PP-2026-0047',5647,1002,2004,'三元前驱体（NCM622）','欧盟新电池法案',46000000.000000,2300.000000,'2026-11-25','2028-11-24','QNVT000047X7',NULL,NULL,'/seal/qnct_epb.png','张涛','2C48056DAE09625896F07D858A18A27893066C098A83382AD402607E2C1564D7','VALID','2026-11-25 17:00:00'),
  (6039,'QN-PP-2026-0048',5648,1002,2004,'三元前驱体（NCM622）','欧盟新电池法案',46000000.000000,2300.000000,'2026-11-25','2028-11-24','QNVT000048X7',NULL,NULL,'/seal/qnct_epb.png','张涛','26BE7C7C5F04EDD8D94FBB1B23AC23993E151A127F7B534DCF36B59DF256A05D','VALID','2026-11-25 17:00:00'),
  (6040,'QN-PP-2026-0049',5649,1003,2006,'饲料级磷酸氢钙','CBAM 过渡期规则',14400000.000000,720.000000,'2026-11-25','2028-11-24','QNVT000049X7',NULL,NULL,'/seal/qnct_epb.png','张涛','CD378464A00EA25A970EE23D6F66786A8C9E3D29E1623171340B5962786DBF72','VALID','2026-11-25 17:00:00'),
  (6041,'QN-PP-2026-0051',5651,1004,2007,'原铝锭','CBAM 过渡期规则',18300000.000000,915.000000,'2026-11-25','2028-11-24','QNVT000051X7',NULL,NULL,'/seal/qnct_epb.png','张涛','F00C96069663B978B31161F462236B63D0E0B177AA41A63A4543438B7FF8BA08','VALID','2026-11-25 17:00:00'),
  (6042,'QN-PP-2026-0052',5652,1004,2007,'原铝锭','CBAM 过渡期规则',18300000.000000,915.000000,'2026-11-25','2028-11-24','QNVT000052X7',NULL,NULL,'/seal/qnct_epb.png','张涛','4BB9F0D0FEC490D4955F22FCDE8601D2CCB1BE663D35FE28D09DBAB25D48A18F','VALID','2026-11-25 17:00:00'),
  (6043,'QN-PP-2026-0053',5653,1004,2007,'原铝锭','CBAM 过渡期规则',18300000.000000,915.000000,'2026-11-25','2028-11-24','QNVT000053X7',NULL,NULL,'/seal/qnct_epb.png','张涛','8AE8417EEA8D04B857FC8AEF3B5E80CC0D2075C910997EE50E11D8A42E8339F5','VALID','2026-11-25 17:00:00'),
  (6044,'QN-PP-2026-0054',5654,1005,2008,'优特钢棒材','ISO 14067',12700000.000000,635.000000,'2026-11-25','2028-11-24','QNVT000054X7',NULL,NULL,'/seal/qnct_epb.png','张涛','2EA48C62C2D8C7A0C8F4ABCEEDB41F80806A317B26DF60146CAA562E17AC56FB','VALID','2026-11-25 17:00:00'),
  (6045,'QN-PP-2026-0055',5655,1006,2009,'P.O 42.5 水泥','CBAM 过渡期规则',13000000.000000,650.000000,'2026-11-25','2028-11-24','QNVT000055X7',NULL,NULL,'/seal/qnct_epb.png','张涛','7D18B31A31E152149FF958D57BAEE73FE72A5B0A2D37766ABE5B3E643A4B5A22','VALID','2026-11-25 17:00:00'),
  (6046,'QN-PP-2026-0057',5657,1010,2013,'三元前驱体（NCM811）','欧盟新电池法案',52000000.000000,2600.000000,'2026-11-25','2028-11-24','QNVT000057X7',NULL,NULL,'/seal/qnct_epb.png','张涛','BA8B2B4B87F120BDB2CAEF56DBB83F3DAD2E7CCD332E2D570B0715EB9470AE45','VALID','2026-11-25 17:00:00'),
  (6047,'QN-PP-2026-0058',5658,1010,2013,'三元前驱体（NCM811）','欧盟新电池法案',52000000.000000,2600.000000,'2026-11-25','2028-11-24','QNVT000058X7',NULL,NULL,'/seal/qnct_epb.png','张涛','DE16E2A9C468CAA88648DB6F7F50B130FB7116E73041046FAD5D807DD561ED23','VALID','2026-11-25 17:00:00'),
  (6048,'QN-PP-2026-0059',5659,1001,2001,'原煤','ISO 14067',87000.000000,4.350000,'2026-11-25','2028-11-24','QNVT000059X7',NULL,NULL,'/seal/qnct_epb.png','张涛','50245302E1488D2051B62A246EBE277A2B7C3B36D0FEF757C2643BE09549A514','VALID','2026-11-25 17:00:00');

-- ----------------------------------------------------------------------------
-- 10.12 物流追踪：出口运输轨迹（国内短驳 + 远洋/中欧班列段）
-- ----------------------------------------------------------------------------
INSERT INTO `ent_logistics_trip` (`id`,`trip_no`,`org_id`,`sc_flow_id`,`plate_no`,`transport_mode`,`start_name`,`start_lng`,`start_lat`,`end_name`,`end_lng`,`end_lat`,`route_json`,`mileage_km`,`status`,`start_time`,`arrive_time`) VALUES
  (6101,'LY-2026-0001',1001,4303,'贵B28866','铁路','盘州红果货场',104.471000,25.717000,'防城港散货码头',108.357000,21.686000,'{"points":[{"name":"盘州红果货场","lng":104.471000,"lat":25.717000},{"name":"防城港散货码头","lng":108.357000,"lat":21.686000}]}',782.5,'IN_TRANSIT','2026-11-22 09:00:00',NULL),
  (6102,'LY-2026-0002',1001,4303,'QF-0231','水运','防城港散货码头',108.357000,21.686000,'德国汉堡港',9.993700,53.551100,'{"points":[{"name":"防城港散货码头","lng":108.357000,"lat":21.686000},{"name":"德国汉堡港","lng":9.993700,"lat":53.551100}]}',11540.0,'IN_TRANSIT','2026-11-22 10:00:00',NULL),
  (6103,'LY-2026-0003',1002,4308,'贵A38912','铁路','贵阳东站',106.630000,26.647000,'深圳盐田港',114.057000,22.543000,'{"points":[{"name":"贵阳东站","lng":106.630000,"lat":26.647000},{"name":"深圳盐田港","lng":114.057000,"lat":22.543000}]}',921.0,'ARRIVED','2026-11-22 11:00:00','2026-11-26 18:30:00'),
  (6104,'LY-2026-0004',1002,4308,'SC-0452','水运','深圳盐田港',114.057000,22.543000,'美国洛杉矶港',-118.244000,34.051000,'{"points":[{"name":"深圳盐田港","lng":114.057000,"lat":22.543000},{"name":"美国洛杉矶港","lng":-118.244000,"lat":34.051000}]}',11520.0,'IN_TRANSIT','2026-11-22 12:00:00',NULL),
  (6105,'LY-2026-0005',1003,4313,'贵A55120','公路','息烽磷化工园',106.732000,27.090000,'防城港化肥码头',108.357000,21.686000,'{"points":[{"name":"息烽磷化工园","lng":106.732000,"lat":27.090000},{"name":"防城港化肥码头","lng":108.357000,"lat":21.686000}]}',682.0,'IN_TRANSIT','2026-11-22 13:00:00',NULL),
  (6106,'LY-2026-0006',1003,4313,'ZY-0031','水运','防城港化肥码头',108.357000,21.686000,'德国汉堡港',9.994000,53.551000,'{"points":[{"name":"防城港化肥码头","lng":108.357000,"lat":21.686000},{"name":"德国汉堡港","lng":9.994000,"lat":53.551000}]}',11540.0,'ARRIVED','2026-11-22 14:00:00','2026-11-26 18:30:00'),
  (6107,'LY-2026-0007',1004,4318,'贵A77031','铁路','贵阳西站',106.630000,26.647000,'上海洋山港',121.473000,31.230000,'{"points":[{"name":"贵阳西站","lng":106.630000,"lat":26.647000},{"name":"上海洋山港","lng":121.473000,"lat":31.230000}]}',1698.0,'IN_TRANSIT','2026-11-22 15:00:00',NULL),
  (6108,'LY-2026-0008',1004,4318,'YL-0077','水运','上海洋山港',121.473000,31.230000,'荷兰鹿特丹港',4.478000,51.945000,'{"points":[{"name":"上海洋山港","lng":121.473000,"lat":31.230000},{"name":"荷兰鹿特丹港","lng":4.478000,"lat":51.945000}]}',11860.0,'IN_TRANSIT','2026-11-22 16:00:00',NULL),
  (6109,'LY-2026-0009',1005,4321,'贵A62108','公路','贵阳特钢物流园',106.630000,26.647000,'深圳蛇口港',114.057000,22.543000,'{"points":[{"name":"贵阳特钢物流园","lng":106.630000,"lat":26.647000},{"name":"深圳蛇口港","lng":114.057000,"lat":22.543000}]}',928.0,'ARRIVED','2026-11-22 17:00:00','2026-11-26 18:30:00'),
  (6110,'LY-2026-0010',1005,4321,'TC-0055','水运','深圳蛇口港',114.057000,22.543000,'阿联酋杰贝阿里港',55.028000,24.993000,'{"points":[{"name":"深圳蛇口港","lng":114.057000,"lat":22.543000},{"name":"阿联酋杰贝阿里港","lng":55.028000,"lat":24.993000}]}',6540.0,'IN_TRANSIT','2026-11-22 18:00:00',NULL),
  (6111,'LY-2026-0011',1006,4324,'贵B35519','公路','水城水泥厂区',104.832000,26.592000,'防城港建材码头',108.357000,21.686000,'{"points":[{"name":"水城水泥厂区","lng":104.832000,"lat":26.592000},{"name":"防城港建材码头","lng":108.357000,"lat":21.686000}]}',756.0,'IN_TRANSIT','2026-11-22 19:00:00',NULL),
  (6112,'LY-2026-0012',1006,4324,'SN-0022','水运','防城港建材码头',108.357000,21.686000,'澳大利亚墨尔本港',144.963000,-37.814000,'{"points":[{"name":"防城港建材码头","lng":108.357000,"lat":21.686000},{"name":"澳大利亚墨尔本港","lng":144.963000,"lat":-37.814000}]}',7218.0,'ARRIVED','2026-11-22 08:00:00','2026-11-26 18:30:00'),
  (6113,'LY-2026-0013',1008,4329,'贵A18370','公路','盘州气化园区',104.471000,25.717000,'防城港危化品码头',108.357000,21.686000,'{"points":[{"name":"盘州气化园区","lng":104.471000,"lat":25.717000},{"name":"防城港危化品码头","lng":108.357000,"lat":21.686000}]}',774.0,'IN_TRANSIT','2026-11-22 09:00:00',NULL),
  (6114,'LY-2026-0014',1008,4329,'HY-0048','水运','防城港危化品码头',108.357000,21.686000,'新加坡裕廊港',103.820000,1.352000,'{"points":[{"name":"防城港危化品码头","lng":108.357000,"lat":21.686000},{"name":"新加坡裕廊港","lng":103.820000,"lat":1.352000}]}',1758.0,'IN_TRANSIT','2026-11-22 10:00:00',NULL),
  (6115,'LY-2026-0015',1010,4332,'贵A99103','铁路','贵阳东站',106.630000,26.647000,'深圳盐田港',114.057000,22.543000,'{"points":[{"name":"贵阳东站","lng":106.630000,"lat":26.647000},{"name":"深圳盐田港","lng":114.057000,"lat":22.543000}]}',921.0,'ARRIVED','2026-11-22 11:00:00','2026-11-26 18:30:00'),
  (6116,'LY-2026-0016',1010,4332,'CG-0036','水运','深圳盐田港',114.057000,22.543000,'美国长滩港',-118.244000,34.051000,'{"points":[{"name":"深圳盐田港","lng":114.057000,"lat":22.543000},{"name":"美国长滩港","lng":-118.244000,"lat":34.051000}]}',11480.0,'IN_TRANSIT','2026-11-22 12:00:00',NULL),
  (6117,'LY-2026-0017',1011,4336,'贵B51210','公路','遵义铝产业园',106.927000,27.725000,'上海洋山港',121.473000,31.230000,'{"points":[{"name":"遵义铝产业园","lng":106.927000,"lat":27.725000},{"name":"上海洋山港","lng":121.473000,"lat":31.230000}]}',1748.0,'IN_TRANSIT','2026-11-22 13:00:00',NULL),
  (6118,'LY-2026-0018',1011,4336,'AL-0021','水运','上海洋山港',121.473000,31.230000,'德国汉堡港',9.994000,53.551000,'{"points":[{"name":"上海洋山港","lng":121.473000,"lat":31.230000},{"name":"德国汉堡港","lng":9.994000,"lat":53.551000}]}',11620.0,'ARRIVED','2026-11-22 14:00:00','2026-11-26 18:30:00'),
  (6119,'LY-2026-0019',1013,4338,'贵A44081','公路','息烽磷铵厂区',106.732000,27.090000,'防城港化肥码头',108.357000,21.686000,'{"points":[{"name":"息烽磷铵厂区","lng":106.732000,"lat":27.090000},{"name":"防城港化肥码头","lng":108.357000,"lat":21.686000}]}',682.0,'IN_TRANSIT','2026-11-22 15:00:00',NULL),
  (6120,'LY-2026-0020',1013,4338,'LH-0065','水运','防城港化肥码头',108.357000,21.686000,'德国汉堡港',9.994000,53.551000,'{"points":[{"name":"防城港化肥码头","lng":108.357000,"lat":21.686000},{"name":"德国汉堡港","lng":9.994000,"lat":53.551000}]}',11540.0,'IN_TRANSIT','2026-11-22 16:00:00',NULL),
  (6121,'LY-2026-0021',1014,4340,'贵B33502','铁路','盘州干沟桥货场',104.471000,25.717000,'防城港散货码头',108.357000,21.686000,'{"points":[{"name":"盘州干沟桥货场","lng":104.471000,"lat":25.717000},{"name":"防城港散货码头","lng":108.357000,"lat":21.686000}]}',782.5,'ARRIVED','2026-11-22 17:00:00','2026-11-26 18:30:00'),
  (6122,'LY-2026-0022',1014,4340,'JM-0058','水运','防城港散货码头',108.357000,21.686000,'韩国釜山港',129.042000,35.179000,'{"points":[{"name":"防城港散货码头","lng":108.357000,"lat":21.686000},{"name":"韩国釜山港","lng":129.042000,"lat":35.179000}]}',2516.0,'IN_TRANSIT','2026-11-22 18:00:00',NULL),
  (6123,'LY-2026-0023',1002,4309,'SC-0488','水运','深圳盐田港',114.057000,22.543000,'德国汉堡港',9.994000,53.551000,'{"points":[{"name":"深圳盐田港","lng":114.057000,"lat":22.543000},{"name":"德国汉堡港","lng":9.994000,"lat":53.551000}]}',11680.0,'IN_TRANSIT','2026-11-22 19:00:00',NULL),
  (6124,'LY-2026-0024',1002,4310,'SC-0491','水运','深圳盐田港',114.057000,22.543000,'美国洛杉矶港',-118.244000,34.051000,'{"points":[{"name":"深圳盐田港","lng":114.057000,"lat":22.543000},{"name":"美国洛杉矶港","lng":-118.244000,"lat":34.051000}]}',11520.0,'ARRIVED','2026-11-22 08:00:00','2026-11-26 18:30:00'),
  (6125,'LY-2026-0025',1003,4315,'ZY-0060','水运','防城港化肥码头',108.357000,21.686000,'新加坡裕廊港',103.820000,1.352000,'{"points":[{"name":"防城港化肥码头","lng":108.357000,"lat":21.686000},{"name":"新加坡裕廊港","lng":103.820000,"lat":1.352000}]}',1758.0,'IN_TRANSIT','2026-11-22 09:00:00',NULL),
  (6126,'LY-2026-0026',1004,4319,'YL-0081','水运','上海洋山港',121.473000,31.230000,'意大利热那亚港',8.900000,44.405000,'{"points":[{"name":"上海洋山港","lng":121.473000,"lat":31.230000},{"name":"意大利热那亚港","lng":8.900000,"lat":44.405000}]}',11960.0,'IN_TRANSIT','2026-11-22 10:00:00',NULL),
  (6127,'LY-2026-0027',1005,4322,'TC-0059','水运','深圳蛇口港',114.057000,22.543000,'德国汉堡港',9.994000,53.551000,'{"points":[{"name":"深圳蛇口港","lng":114.057000,"lat":22.543000},{"name":"德国汉堡港","lng":9.994000,"lat":53.551000}]}',11710.0,'ARRIVED','2026-11-22 11:00:00','2026-11-26 18:30:00'),
  (6128,'LY-2026-0028',1006,4325,'SN-0026','水运','防城港建材码头',108.357000,21.686000,'阿联酋杰贝阿里港',55.028000,24.993000,'{"points":[{"name":"防城港建材码头","lng":108.357000,"lat":21.686000},{"name":"阿联酋杰贝阿里港","lng":55.028000,"lat":24.993000}]}',5690.0,'IN_TRANSIT','2026-11-22 12:00:00',NULL),
  (6129,'LY-2026-0029',1010,4334,'CG-0042','水运','深圳盐田港',114.057000,22.543000,'韩国釜山港',129.042000,35.179000,'{"points":[{"name":"深圳盐田港","lng":114.057000,"lat":22.543000},{"name":"韩国釜山港","lng":129.042000,"lat":35.179000}]}',2390.0,'IN_TRANSIT','2026-11-22 13:00:00',NULL),
  (6130,'LY-2026-0030',1007,NULL,'贵A10001','铁路','盘州电厂铁路专用线',104.471000,25.717000,'盘江精煤洗选厂',104.471000,25.717000,'{"points":[{"name":"盘州电厂铁路专用线","lng":104.471000,"lat":25.717000},{"name":"盘江精煤洗选厂","lng":104.471000,"lat":25.717000}]}',28.0,'ARRIVED','2026-11-22 14:00:00','2026-11-26 18:30:00'),
  (6131,'LY-2026-0031',1001,4303,'贵B28866','铁路','盘州红果货场',104.471000,25.717000,'防城港散货码头',108.357000,21.686000,'{"points":[{"name":"盘州红果货场","lng":104.471000,"lat":25.717000},{"name":"防城港散货码头","lng":108.357000,"lat":21.686000}]}',782.5,'IN_TRANSIT','2026-11-22 15:00:00',NULL),
  (6133,'LY-2026-0033',1002,4308,'贵A38912','铁路','贵阳东站',106.630000,26.647000,'深圳盐田港',114.057000,22.543000,'{"points":[{"name":"贵阳东站","lng":106.630000,"lat":26.647000},{"name":"深圳盐田港","lng":114.057000,"lat":22.543000}]}',921.0,'ARRIVED','2026-11-22 17:00:00','2026-11-26 18:30:00'),
  (6134,'LY-2026-0034',1002,4308,'SC-0452','水运','深圳盐田港',114.057000,22.543000,'美国洛杉矶港',-118.244000,34.051000,'{"points":[{"name":"深圳盐田港","lng":114.057000,"lat":22.543000},{"name":"美国洛杉矶港","lng":-118.244000,"lat":34.051000}]}',11520.0,'IN_TRANSIT','2026-11-22 18:00:00',NULL),
  (6135,'LY-2026-0035',1003,4313,'贵A55120','公路','息烽磷化工园',106.732000,27.090000,'防城港化肥码头',108.357000,21.686000,'{"points":[{"name":"息烽磷化工园","lng":106.732000,"lat":27.090000},{"name":"防城港化肥码头","lng":108.357000,"lat":21.686000}]}',682.0,'IN_TRANSIT','2026-11-22 19:00:00',NULL),
  (6136,'LY-2026-0036',1003,4313,'ZY-0031','水运','防城港化肥码头',108.357000,21.686000,'德国汉堡港',9.994000,53.551000,'{"points":[{"name":"防城港化肥码头","lng":108.357000,"lat":21.686000},{"name":"德国汉堡港","lng":9.994000,"lat":53.551000}]}',11540.0,'ARRIVED','2026-11-22 08:00:00','2026-11-26 18:30:00'),
  (6137,'LY-2026-0037',1004,4318,'贵A77031','铁路','贵阳西站',106.630000,26.647000,'上海洋山港',121.473000,31.230000,'{"points":[{"name":"贵阳西站","lng":106.630000,"lat":26.647000},{"name":"上海洋山港","lng":121.473000,"lat":31.230000}]}',1698.0,'IN_TRANSIT','2026-11-22 09:00:00',NULL),
  (6138,'LY-2026-0038',1004,4318,'YL-0077','水运','上海洋山港',121.473000,31.230000,'荷兰鹿特丹港',4.478000,51.945000,'{"points":[{"name":"上海洋山港","lng":121.473000,"lat":31.230000},{"name":"荷兰鹿特丹港","lng":4.478000,"lat":51.945000}]}',11860.0,'IN_TRANSIT','2026-11-22 10:00:00',NULL),
  (6139,'LY-2026-0039',1005,4321,'贵A62108','公路','贵阳特钢物流园',106.630000,26.647000,'深圳蛇口港',114.057000,22.543000,'{"points":[{"name":"贵阳特钢物流园","lng":106.630000,"lat":26.647000},{"name":"深圳蛇口港","lng":114.057000,"lat":22.543000}]}',928.0,'ARRIVED','2026-11-22 11:00:00','2026-11-26 18:30:00'),
  (6140,'LY-2026-0040',1005,4321,'TC-0055','水运','深圳蛇口港',114.057000,22.543000,'阿联酋杰贝阿里港',55.028000,24.993000,'{"points":[{"name":"深圳蛇口港","lng":114.057000,"lat":22.543000},{"name":"阿联酋杰贝阿里港","lng":55.028000,"lat":24.993000}]}',6540.0,'IN_TRANSIT','2026-11-22 12:00:00',NULL),
  (6141,'LY-2026-0041',1006,4324,'贵B35519','公路','水城水泥厂区',104.832000,26.592000,'防城港建材码头',108.357000,21.686000,'{"points":[{"name":"水城水泥厂区","lng":104.832000,"lat":26.592000},{"name":"防城港建材码头","lng":108.357000,"lat":21.686000}]}',756.0,'IN_TRANSIT','2026-11-22 13:00:00',NULL),
  (6142,'LY-2026-0042',1006,4324,'SN-0022','水运','防城港建材码头',108.357000,21.686000,'澳大利亚墨尔本港',144.963000,-37.814000,'{"points":[{"name":"防城港建材码头","lng":108.357000,"lat":21.686000},{"name":"澳大利亚墨尔本港","lng":144.963000,"lat":-37.814000}]}',7218.0,'ARRIVED','2026-11-22 14:00:00','2026-11-26 18:30:00'),
  (6143,'LY-2026-0043',1008,4329,'贵A18370','公路','盘州气化园区',104.471000,25.717000,'防城港危化品码头',108.357000,21.686000,'{"points":[{"name":"盘州气化园区","lng":104.471000,"lat":25.717000},{"name":"防城港危化品码头","lng":108.357000,"lat":21.686000}]}',774.0,'IN_TRANSIT','2026-11-22 15:00:00',NULL),
  (6144,'LY-2026-0044',1008,4329,'HY-0048','水运','防城港危化品码头',108.357000,21.686000,'新加坡裕廊港',103.820000,1.352000,'{"points":[{"name":"防城港危化品码头","lng":108.357000,"lat":21.686000},{"name":"新加坡裕廊港","lng":103.820000,"lat":1.352000}]}',1758.0,'IN_TRANSIT','2026-11-22 16:00:00',NULL),
  (6145,'LY-2026-0045',1010,4332,'贵A99103','铁路','贵阳东站',106.630000,26.647000,'深圳盐田港',114.057000,22.543000,'{"points":[{"name":"贵阳东站","lng":106.630000,"lat":26.647000},{"name":"深圳盐田港","lng":114.057000,"lat":22.543000}]}',921.0,'ARRIVED','2026-11-22 17:00:00','2026-11-26 18:30:00'),
  (6146,'LY-2026-0046',1010,4332,'CG-0036','水运','深圳盐田港',114.057000,22.543000,'美国长滩港',-118.244000,34.051000,'{"points":[{"name":"深圳盐田港","lng":114.057000,"lat":22.543000},{"name":"美国长滩港","lng":-118.244000,"lat":34.051000}]}',11480.0,'IN_TRANSIT','2026-11-22 18:00:00',NULL),
  (6147,'LY-2026-0047',1011,4336,'贵B51210','公路','遵义铝产业园',106.927000,27.725000,'上海洋山港',121.473000,31.230000,'{"points":[{"name":"遵义铝产业园","lng":106.927000,"lat":27.725000},{"name":"上海洋山港","lng":121.473000,"lat":31.230000}]}',1748.0,'IN_TRANSIT','2026-11-22 19:00:00',NULL),
  (6148,'LY-2026-0048',1011,4336,'AL-0021','水运','上海洋山港',121.473000,31.230000,'德国汉堡港',9.994000,53.551000,'{"points":[{"name":"上海洋山港","lng":121.473000,"lat":31.230000},{"name":"德国汉堡港","lng":9.994000,"lat":53.551000}]}',11620.0,'ARRIVED','2026-11-22 08:00:00','2026-11-26 18:30:00'),
  (6149,'LY-2026-0049',1013,4338,'贵A44081','公路','息烽磷铵厂区',106.732000,27.090000,'防城港化肥码头',108.357000,21.686000,'{"points":[{"name":"息烽磷铵厂区","lng":106.732000,"lat":27.090000},{"name":"防城港化肥码头","lng":108.357000,"lat":21.686000}]}',682.0,'IN_TRANSIT','2026-11-22 09:00:00',NULL),
  (6150,'LY-2026-0050',1013,4338,'LH-0065','水运','防城港化肥码头',108.357000,21.686000,'德国汉堡港',9.994000,53.551000,'{"points":[{"name":"防城港化肥码头","lng":108.357000,"lat":21.686000},{"name":"德国汉堡港","lng":9.994000,"lat":53.551000}]}',11540.0,'IN_TRANSIT','2026-11-22 10:00:00',NULL),
  (6151,'LY-2026-0051',1014,4340,'贵B33502','铁路','盘州干沟桥货场',104.471000,25.717000,'防城港散货码头',108.357000,21.686000,'{"points":[{"name":"盘州干沟桥货场","lng":104.471000,"lat":25.717000},{"name":"防城港散货码头","lng":108.357000,"lat":21.686000}]}',782.5,'ARRIVED','2026-11-22 11:00:00','2026-11-26 18:30:00'),
  (6152,'LY-2026-0052',1014,4340,'JM-0058','水运','防城港散货码头',108.357000,21.686000,'韩国釜山港',129.042000,35.179000,'{"points":[{"name":"防城港散货码头","lng":108.357000,"lat":21.686000},{"name":"韩国釜山港","lng":129.042000,"lat":35.179000}]}',2516.0,'IN_TRANSIT','2026-11-22 12:00:00',NULL),
  (6153,'LY-2026-0053',1002,4309,'SC-0488','水运','深圳盐田港',114.057000,22.543000,'德国汉堡港',9.994000,53.551000,'{"points":[{"name":"深圳盐田港","lng":114.057000,"lat":22.543000},{"name":"德国汉堡港","lng":9.994000,"lat":53.551000}]}',11680.0,'IN_TRANSIT','2026-11-22 13:00:00',NULL),
  (6154,'LY-2026-0054',1002,4310,'SC-0491','水运','深圳盐田港',114.057000,22.543000,'美国洛杉矶港',-118.244000,34.051000,'{"points":[{"name":"深圳盐田港","lng":114.057000,"lat":22.543000},{"name":"美国洛杉矶港","lng":-118.244000,"lat":34.051000}]}',11520.0,'ARRIVED','2026-11-22 14:00:00','2026-11-26 18:30:00'),
  (6155,'LY-2026-0055',1003,4315,'ZY-0060','水运','防城港化肥码头',108.357000,21.686000,'新加坡裕廊港',103.820000,1.352000,'{"points":[{"name":"防城港化肥码头","lng":108.357000,"lat":21.686000},{"name":"新加坡裕廊港","lng":103.820000,"lat":1.352000}]}',1758.0,'IN_TRANSIT','2026-11-22 15:00:00',NULL),
  (6156,'LY-2026-0056',1004,4319,'YL-0081','水运','上海洋山港',121.473000,31.230000,'意大利热那亚港',8.900000,44.405000,'{"points":[{"name":"上海洋山港","lng":121.473000,"lat":31.230000},{"name":"意大利热那亚港","lng":8.900000,"lat":44.405000}]}',11960.0,'IN_TRANSIT','2026-11-22 16:00:00',NULL),
  (6157,'LY-2026-0057',1005,4322,'TC-0059','水运','深圳蛇口港',114.057000,22.543000,'德国汉堡港',9.994000,53.551000,'{"points":[{"name":"深圳蛇口港","lng":114.057000,"lat":22.543000},{"name":"德国汉堡港","lng":9.994000,"lat":53.551000}]}',11710.0,'ARRIVED','2026-11-22 17:00:00','2026-11-26 18:30:00'),
  (6158,'LY-2026-0058',1006,4325,'SN-0026','水运','防城港建材码头',108.357000,21.686000,'阿联酋杰贝阿里港',55.028000,24.993000,'{"points":[{"name":"防城港建材码头","lng":108.357000,"lat":21.686000},{"name":"阿联酋杰贝阿里港","lng":55.028000,"lat":24.993000}]}',5690.0,'IN_TRANSIT','2026-11-22 18:00:00',NULL),
  (6159,'LY-2026-0059',1010,4334,'CG-0042','水运','深圳盐田港',114.057000,22.543000,'韩国釜山港',129.042000,35.179000,'{"points":[{"name":"深圳盐田港","lng":114.057000,"lat":22.543000},{"name":"韩国釜山港","lng":129.042000,"lat":35.179000}]}',2390.0,'IN_TRANSIT','2026-11-22 19:00:00',NULL),
  (6160,'LY-2026-0060',1007,NULL,'贵A10001','铁路','盘州电厂铁路专用线',104.471000,25.717000,'盘江精煤洗选厂',104.471000,25.717000,'{"points":[{"name":"盘州电厂铁路专用线","lng":104.471000,"lat":25.717000},{"name":"盘江精煤洗选厂","lng":104.471000,"lat":25.717000}]}',28.0,'ARRIVED','2026-11-22 08:00:00','2026-11-26 18:30:00');

-- ----------------------------------------------------------------------------
-- 10.13 绿色金融：企业信誉档案 + 授信申请
-- ----------------------------------------------------------------------------
INSERT INTO `fin_credit_profile` (`id`,`org_id`,`score`,`level`,`score_detail_json`,`base_quota`,`credit_quota`,`history_count`,`apply_count`,`calc_time`) VALUES
  (6201,1001,88.50,'AA','{"completeness":86,"timeliness":92,"stability":85,"compliance":91}',60000.00,53100.00,12,6,'2026-11-20 08:30:00'),
  (6202,1002,94.20,'AAA','{"completeness":96,"timeliness":94,"stability":92,"compliance":95}',120000.00,113040.00,9,7,'2026-11-20 08:30:00'),
  (6203,1003,85.30,'AA','{"completeness":83,"timeliness":87,"stability":84,"compliance":88}',90000.00,76770.00,8,5,'2026-11-20 08:30:00'),
  (6204,1004,82.10,'AA','{"completeness":80,"timeliness":84,"stability":81,"compliance":85}',80000.00,65680.00,7,5,'2026-11-20 08:30:00'),
  (6205,1005,78.60,'A','{"completeness":76,"timeliness":80,"stability":78,"compliance":82}',60000.00,47160.00,5,3,'2026-11-20 08:30:00'),
  (6206,1006,75.40,'A','{"completeness":73,"timeliness":77,"stability":74,"compliance":80}',55000.00,41470.00,4,3,'2026-11-20 08:30:00'),
  (6207,1007,79.20,'A','{"completeness":81,"timeliness":78,"stability":77,"compliance":82}',70000.00,55440.00,6,3,'2026-11-20 08:30:00'),
  (6208,1008,81.80,'AA','{"completeness":79,"timeliness":86,"stability":80,"compliance":84}',65000.00,53170.00,5,4,'2026-11-20 08:30:00'),
  (6209,1009,61.50,'B','{"completeness":58,"timeliness":60,"stability":61,"compliance":70}',30000.00,18450.00,2,1,'2026-11-20 08:30:00'),
  (6210,1010,92.80,'AAA','{"completeness":95,"timeliness":92,"stability":91,"compliance":94}',100000.00,92800.00,8,6,'2026-11-20 08:30:00'),
  (6211,1011,80.40,'AA','{"completeness":78,"timeliness":82,"stability":80,"compliance":83}',70000.00,56280.00,4,3,'2026-11-20 08:30:00'),
  (6212,1012,66.30,'B','{"completeness":62,"timeliness":64,"stability":66,"compliance":75}',30000.00,19890.00,2,1,'2026-11-20 08:30:00'),
  (6213,1013,77.10,'A','{"completeness":75,"timeliness":79,"stability":76,"compliance":81}',65000.00,50115.00,3,2,'2026-11-20 08:30:00'),
  (6214,1014,84.60,'AA','{"completeness":82,"timeliness":88,"stability":83,"compliance":86}',75000.00,63450.00,6,4,'2026-11-20 08:30:00'),
  (6215,1015,68.90,'B','{"completeness":65,"timeliness":67,"stability":68,"compliance":78}',35000.00,24115.00,2,1,'2026-11-20 08:30:00');

INSERT INTO `fin_credit_apply` (`id`,`apply_no`,`org_id`,`bank_name`,`apply_quota`,`purpose`,`remark`,`status`) VALUES
  (6301,'XD-2026-0001',1001,'贵阳银行',1250.00,'供应链绿色采购',NULL,'SUBMITTED'),
  (6302,'XD-2026-0002',1002,'中国工商银行贵州省分行',2000.00,'经营周转',NULL,'SUBMITTED'),
  (6303,'XD-2026-0003',1003,'中国建设银行贵州省分行',2750.00,'能效提升',NULL,'SUBMITTED'),
  (6304,'XD-2026-0004',1004,'中国银行贵州省分行',3500.00,'废水处理改造',NULL,'SUBMITTED'),
  (6305,'XD-2026-0005',1005,'兴业银行贵阳分行',4250.00,'余热回收',NULL,'APPROVING'),
  (6306,'XD-2026-0006',1006,'招商银行贵阳分行',5000.00,'清洁运输车辆购置',NULL,'APPROVING'),
  (6307,'XD-2026-0007',1007,'华夏银行贵阳分行',5750.00,'数字化碳管理平台建设',NULL,'APPROVING'),
  (6308,'XD-2026-0008',1008,'贵州银行',6500.00,'低碳改造',NULL,'APPROVING'),
  (6309,'XD-2026-0009',1009,'贵阳银行',7250.00,'供应链绿色采购',NULL,'APPROVING'),
  (6310,'XD-2026-0010',1010,'中国工商银行贵州省分行',8000.00,'经营周转',NULL,'APPROVING'),
  (6311,'XD-2026-0011',1011,'中国建设银行贵州省分行',8750.00,'能效提升','绿色金融贷前审查通过。','APPROVED'),
  (6312,'XD-2026-0012',1012,'中国银行贵州省分行',9500.00,'废水处理改造','绿色金融贷前审查通过。','APPROVED'),
  (6313,'XD-2026-0013',1013,'兴业银行贵阳分行',10250.00,'余热回收','绿色金融贷前审查通过。','APPROVED'),
  (6314,'XD-2026-0014',1014,'招商银行贵阳分行',11000.00,'清洁运输车辆购置','绿色金融贷前审查通过。','APPROVED'),
  (6315,'XD-2026-0015',1015,'华夏银行贵阳分行',11750.00,'数字化碳管理平台建设','绿色金融贷前审查通过。','APPROVED'),
  (6316,'XD-2026-0016',1001,'贵州银行',12500.00,'低碳改造','绿色金融贷前审查通过。','APPROVED'),
  (6317,'XD-2026-0017',1002,'贵阳银行',13250.00,'供应链绿色采购','授信材料与碳数据暂不匹配，需补充最新核算报告。','REJECTED'),
  (6318,'XD-2026-0018',1003,'中国工商银行贵州省分行',14000.00,'经营周转','授信材料与碳数据暂不匹配，需补充最新核算报告。','REJECTED'),
  (6319,'XD-2026-0019',1004,'中国建设银行贵州省分行',14750.00,'能效提升','授信材料与碳数据暂不匹配，需补充最新核算报告。','REJECTED'),
  (6320,'XD-2026-0020',1005,'中国银行贵州省分行',15500.00,'废水处理改造','授信材料与碳数据暂不匹配，需补充最新核算报告。','REJECTED');

-- ----------------------------------------------------------------------------
-- 10.14 监管域：异常预警 / 线下核查 / 执法打卡 / 整改事项与预算
-- ----------------------------------------------------------------------------
INSERT INTO `gov_anomaly_alert` (`id`,`alert_no`,`org_id`,`data_type`,`data_id`,`rule_code`,`alert_level`,`alert_desc`,`compare_desc`,`status`,`handler_id`,`handle_time`) VALUES
  (6401,'YJ-2026-0001',1001,'REPORT',5302,'R_FACTOR_MISMATCH','MEDIUM','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际19.0%','IGNORED',2,'2026-11-23 16:00:00'),
  (6402,'YJ-2026-0002',1002,'PACKAGE',5402,'R_COMPLETE_LACK','LOW','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际20.0%','PENDING',NULL,NULL),
  (6403,'YJ-2026-0003',1003,'APPLICATION',5603,'R_SCOPE_GAP','HIGH','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际21.0%','PENDING',NULL,NULL),
  (6404,'YJ-2026-0004',1004,'ACTIVITY',3005,'R_EXPORT_EVIDENCE','MEDIUM','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际22.0%','HANDLED',2,'2026-11-24 09:30:00'),
  (6405,'YJ-2026-0005',1005,'ACTIVITY',3005,'R_WAVE_SPIKE','LOW','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际23.0%','IGNORED',2,'2026-11-23 16:00:00'),
  (6406,'YJ-2026-0006',1006,'REPORT',5307,'R_FACTOR_MISMATCH','HIGH','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际24.0%','PENDING',NULL,NULL),
  (6407,'YJ-2026-0007',1007,'PACKAGE',5407,'R_COMPLETE_LACK','MEDIUM','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际25.0%','PENDING',NULL,NULL),
  (6408,'YJ-2026-0008',1008,'APPLICATION',5608,'R_SCOPE_GAP','LOW','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际26.0%','HANDLED',2,'2026-11-24 09:30:00'),
  (6409,'YJ-2026-0009',1010,'ACTIVITY',3010,'R_EXPORT_EVIDENCE','HIGH','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际27.0%','IGNORED',2,'2026-11-23 16:00:00'),
  (6410,'YJ-2026-0010',1011,'ACTIVITY',3010,'R_WAVE_SPIKE','MEDIUM','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际28.0%','PENDING',NULL,NULL),
  (6411,'YJ-2026-0011',1013,'REPORT',5312,'R_FACTOR_MISMATCH','LOW','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际29.0%','PENDING',NULL,NULL),
  (6412,'YJ-2026-0012',1014,'PACKAGE',5412,'R_COMPLETE_LACK','HIGH','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际30.0%','HANDLED',2,'2026-11-24 09:30:00'),
  (6413,'YJ-2026-0013',1001,'APPLICATION',5613,'R_SCOPE_GAP','MEDIUM','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际31.0%','IGNORED',2,'2026-11-23 16:00:00'),
  (6414,'YJ-2026-0014',1002,'ACTIVITY',3015,'R_EXPORT_EVIDENCE','LOW','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际32.0%','PENDING',NULL,NULL),
  (6415,'YJ-2026-0015',1003,'ACTIVITY',3015,'R_WAVE_SPIKE','HIGH','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际33.0%','PENDING',NULL,NULL),
  (6416,'YJ-2026-0016',1004,'REPORT',5317,'R_FACTOR_MISMATCH','MEDIUM','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际34.0%','HANDLED',2,'2026-11-24 09:30:00'),
  (6417,'YJ-2026-0017',1005,'PACKAGE',5417,'R_COMPLETE_LACK','LOW','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际35.0%','IGNORED',2,'2026-11-23 16:00:00'),
  (6418,'YJ-2026-0018',1006,'APPLICATION',5618,'R_SCOPE_GAP','HIGH','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际36.0%','PENDING',NULL,NULL),
  (6419,'YJ-2026-0019',1007,'ACTIVITY',3020,'R_EXPORT_EVIDENCE','MEDIUM','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际37.0%','PENDING',NULL,NULL),
  (6420,'YJ-2026-0020',1008,'ACTIVITY',3020,'R_WAVE_SPIKE','LOW','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际18.0%','HANDLED',2,'2026-11-24 09:30:00'),
  (6421,'YJ-2026-0021',1010,'REPORT',5302,'R_FACTOR_MISMATCH','HIGH','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际19.0%','IGNORED',2,'2026-11-23 16:00:00'),
  (6422,'YJ-2026-0022',1011,'PACKAGE',5422,'R_COMPLETE_LACK','MEDIUM','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际20.0%','PENDING',NULL,NULL),
  (6423,'YJ-2026-0023',1013,'APPLICATION',5623,'R_SCOPE_GAP','LOW','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际21.0%','PENDING',NULL,NULL),
  (6424,'YJ-2026-0024',1014,'ACTIVITY',3025,'R_EXPORT_EVIDENCE','HIGH','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际22.0%','HANDLED',2,'2026-11-24 09:30:00'),
  (6425,'YJ-2026-0025',1001,'ACTIVITY',3025,'R_WAVE_SPIKE','MEDIUM','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际23.0%','IGNORED',2,'2026-11-23 16:00:00'),
  (6426,'YJ-2026-0026',1002,'REPORT',5307,'R_FACTOR_MISMATCH','LOW','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际24.0%','PENDING',NULL,NULL),
  (6427,'YJ-2026-0027',1003,'PACKAGE',5427,'R_COMPLETE_LACK','HIGH','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际25.0%','PENDING',NULL,NULL),
  (6428,'YJ-2026-0028',1004,'APPLICATION',5628,'R_SCOPE_GAP','MEDIUM','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际26.0%','HANDLED',2,'2026-11-24 09:30:00'),
  (6429,'YJ-2026-0029',1005,'ACTIVITY',3030,'R_EXPORT_EVIDENCE','LOW','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际27.0%','IGNORED',2,'2026-11-23 16:00:00'),
  (6430,'YJ-2026-0030',1006,'ACTIVITY',3030,'R_WAVE_SPIKE','HIGH','活动数据环比波动或因子口径与CBAM出口批次不一致','阈值±20% vs 实际28.0%','PENDING',NULL,NULL);

INSERT INTO `gov_inspection_task` (`id`,`task_no`,`title`,`org_id`,`type`,`leader_id`,`executor_id`,`plan_start`,`plan_end`,`address`,`lng`,`lat`,`radius_m`,`desc`,`status`,`finish_time`) VALUES
  (6501,'HC-2026-0001','针对出口产品碳数据开...',1001,'现场执法',2,5,'2026-11-22 09:00:00','2026-11-23 18:00:00','盘州一矿1202采面',104.471000,25.717000,210,'针对出口产品碳数据开展现场执法，核对活动数据、化验单与供应链凭证。','DONE','2026-11-24 17:20:00'),
  (6502,'HC-2026-0002','针对出口产品碳数据开...',1002,'飞检',2,18,'2026-11-23 09:00:00','2026-11-24 18:00:00','铜仁前驱体车间D线',109.189000,27.731000,220,'针对出口产品碳数据开展飞检，核对活动数据、化验单与供应链凭证。','DONE','2026-11-24 17:20:00'),
  (6503,'HC-2026-0003','针对出口产品碳数据开...',1003,'数据核查',2,5,'2026-11-24 09:00:00','2026-11-25 18:00:00','磷铵厂2号装置',106.732000,27.090000,230,'针对出口产品碳数据开展数据核查，核对活动数据、化验单与供应链凭证。','DONE','2026-11-24 17:20:00'),
  (6504,'HC-2026-0004','针对出口产品碳数据开...',1004,'现场执法',2,18,'2026-11-25 09:00:00','2026-11-26 18:00:00','电解一车间288槽',106.650000,26.647000,240,'针对出口产品碳数据开展现场执法，核对活动数据、化验单与供应链凭证。','DONE','2026-11-24 17:20:00'),
  (6505,'HC-2026-0005','针对出口产品碳数据开...',1005,'飞检',2,5,'2026-11-26 09:00:00','2026-11-27 18:00:00','炼钢车间1号炉',106.700000,26.600000,250,'针对出口产品碳数据开展飞检，核对活动数据、化验单与供应链凭证。','DONE','2026-11-24 17:20:00'),
  (6506,'HC-2026-0006','针对出口产品碳数据开...',1006,'数据核查',2,18,'2026-11-21 09:00:00','2026-11-22 18:00:00','二号回转窑熟料线',104.832000,26.592000,260,'针对出口产品碳数据开展数据核查，核对活动数据、化验单与供应链凭证。','DONE','2026-11-24 17:20:00'),
  (6507,'HC-2026-0007','针对出口产品碳数据开...',1007,'现场执法',2,5,'2026-11-22 09:00:00','2026-11-23 18:00:00','3号600MW机组',104.600000,25.810000,270,'针对出口产品碳数据开展现场执法，核对活动数据、化验单与供应链凭证。','DOING',NULL),
  (6508,'HC-2026-0008','针对出口产品碳数据开...',1008,'飞检',2,18,'2026-11-23 09:00:00','2026-11-24 18:00:00','煤气化制氢装置',104.471000,25.717000,280,'针对出口产品碳数据开展飞检，核对活动数据、化验单与供应链凭证。','DOING',NULL),
  (6509,'HC-2026-0009','针对出口产品碳数据开...',1010,'数据核查',2,5,'2026-11-24 09:00:00','2026-11-25 18:00:00','前驱体车间A线',109.189000,27.731000,290,'针对出口产品碳数据开展数据核查，核对活动数据、化验单与供应链凭证。','DOING',NULL),
  (6510,'HC-2026-0010','针对出口产品碳数据开...',1011,'现场执法',2,18,'2026-11-25 09:00:00','2026-11-26 18:00:00','电解二车间220槽',106.927000,27.725000,300,'针对出口产品碳数据开展现场执法，核对活动数据、化验单与供应链凭证。','DOING',NULL),
  (6511,'HC-2026-0011','针对出口产品碳数据开...',1013,'飞检',2,5,'2026-11-26 09:00:00','2026-11-27 18:00:00','磷铵厂1号装置',106.732000,27.090000,310,'针对出口产品碳数据开展飞检，核对活动数据、化验单与供应链凭证。','DOING',NULL),
  (6512,'HC-2026-0012','针对出口产品碳数据开...',1014,'数据核查',2,18,'2026-11-21 09:00:00','2026-11-22 18:00:00','干沟桥洗选厂',104.471000,25.717000,320,'针对出口产品碳数据开展数据核查，核对活动数据、化验单与供应链凭证。','DOING',NULL),
  (6513,'HC-2026-0013','针对出口产品碳数据开...',1001,'现场执法',2,5,'2026-11-22 09:00:00','2026-11-23 18:00:00','盘州一矿1202采面',104.471000,25.717000,330,'针对出口产品碳数据开展现场执法，核对活动数据、化验单与供应链凭证。','PENDING',NULL),
  (6514,'HC-2026-0014','针对出口产品碳数据开...',1002,'飞检',2,18,'2026-11-23 09:00:00','2026-11-24 18:00:00','铜仁前驱体车间D线',109.189000,27.731000,340,'针对出口产品碳数据开展飞检，核对活动数据、化验单与供应链凭证。','PENDING',NULL),
  (6515,'HC-2026-0015','针对出口产品碳数据开...',1003,'数据核查',2,5,'2026-11-24 09:00:00','2026-11-25 18:00:00','磷铵厂2号装置',106.732000,27.090000,350,'针对出口产品碳数据开展数据核查，核对活动数据、化验单与供应链凭证。','PENDING',NULL),
  (6516,'HC-2026-0016','针对出口产品碳数据开...',1004,'现场执法',2,18,'2026-11-25 09:00:00','2026-11-26 18:00:00','电解一车间288槽',106.650000,26.647000,360,'针对出口产品碳数据开展现场执法，核对活动数据、化验单与供应链凭证。','PENDING',NULL),
  (6517,'HC-2026-0017','针对出口产品碳数据开...',1005,'飞检',2,5,'2026-11-26 09:00:00','2026-11-27 18:00:00','炼钢车间1号炉',106.700000,26.600000,370,'针对出口产品碳数据开展飞检，核对活动数据、化验单与供应链凭证。','OVERDUE',NULL),
  (6518,'HC-2026-0018','针对出口产品碳数据开...',1006,'数据核查',2,18,'2026-11-21 09:00:00','2026-11-22 18:00:00','二号回转窑熟料线',104.832000,26.592000,380,'针对出口产品碳数据开展数据核查，核对活动数据、化验单与供应链凭证。','OVERDUE',NULL),
  (6519,'HC-2026-0019','针对出口产品碳数据开...',1007,'现场执法',2,5,'2026-11-22 09:00:00','2026-11-23 18:00:00','3号600MW机组',104.600000,25.810000,390,'针对出口产品碳数据开展现场执法，核对活动数据、化验单与供应链凭证。','OVERDUE',NULL),
  (6520,'HC-2026-0020','针对出口产品碳数据开...',1008,'飞检',2,18,'2026-11-23 09:00:00','2026-11-24 18:00:00','煤气化制氢装置',104.471000,25.717000,400,'针对出口产品碳数据开展飞检，核对活动数据、化验单与供应链凭证。','OVERDUE',NULL);

INSERT INTO `gov_checkin_record` (`id`,`task_id`,`user_id`,`checkin_time`,`lng`,`lat`,`accuracy`,`address`,`distance_m`,`photo_file_id`,`device_info`,`status`) VALUES
  (6601,6501,5,'2026-11-22 10:15:00',104.4722000,25.7179000,8.50,'盘州一矿1202采面',100.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID'),
  (6602,6502,18,'2026-11-23 10:15:00',109.1902000,27.7319000,8.50,'铜仁前驱体车间D线',122.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID'),
  (6603,6503,5,'2026-11-24 10:15:00',106.7332000,27.0909000,8.50,'磷铵厂2号装置',144.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID'),
  (6604,6504,18,'2026-11-25 10:15:00',106.6512000,26.6479000,8.50,'电解一车间288槽',166.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID'),
  (6605,6505,5,'2026-11-26 10:15:00',106.7012000,26.6009000,8.50,'炼钢车间1号炉',78.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID'),
  (6606,6506,18,'2026-11-21 10:15:00',104.8332000,26.5929000,8.50,'二号回转窑熟料线',100.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID'),
  (6607,6507,5,'2026-11-22 10:15:00',104.6012000,25.8109000,8.50,'3号600MW机组',122.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID'),
  (6608,6508,18,'2026-11-23 10:15:00',104.4722000,25.7179000,8.50,'煤气化制氢装置',144.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID'),
  (6609,6509,5,'2026-11-24 10:15:00',109.1902000,27.7319000,8.50,'前驱体车间A线',166.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID'),
  (6610,6510,18,'2026-11-25 10:15:00',106.9282000,27.7259000,8.50,'电解二车间220槽',78.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID'),
  (6611,6511,5,'2026-11-26 10:15:00',106.7332000,27.0909000,8.50,'磷铵厂1号装置',100.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID'),
  (6612,6512,18,'2026-11-21 10:15:00',104.4722000,25.7179000,8.50,'干沟桥洗选厂',122.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID'),
  (6613,6513,5,'2026-11-22 10:15:00',104.4722000,25.7179000,8.50,'盘州一矿1202采面',144.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID'),
  (6614,6514,18,'2026-11-23 10:15:00',109.1902000,27.7319000,8.50,'铜仁前驱体车间D线',166.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID'),
  (6615,6515,5,'2026-11-24 10:15:00',106.7332000,27.0909000,8.50,'磷铵厂2号装置',78.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID'),
  (6616,6516,18,'2026-11-25 10:15:00',106.6512000,26.6479000,8.50,'电解一车间288槽',100.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID'),
  (6617,6517,5,'2026-11-26 10:15:00',106.7012000,26.6009000,8.50,'炼钢车间1号炉',122.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID'),
  (6618,6518,18,'2026-11-21 10:15:00',104.8332000,26.5929000,8.50,'二号回转窑熟料线',144.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID'),
  (6619,6519,5,'2026-11-22 10:15:00',104.6012000,25.8109000,8.50,'3号600MW机组',166.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID'),
  (6620,6520,18,'2026-11-23 10:15:00',104.4722000,25.7179000,8.50,'煤气化制氢装置',78.00,NULL,'HUAWEI Mate 60 Pro / HMSC 2.0','VALID');

INSERT INTO `ent_rectify_issue` (`id`,`issue_no`,`org_id`,`source_type`,`topic`,`risk_level`,`status`) VALUES
  (6701,'ZG-2026-101',1001,'初审退回','出口欧盟精煤运输因子口径与CBAM不一致','HIGH','PENDING'),
  (6702,'ZG-2026-102',1001,'波动预警','范围一干燥窑原煤环比 +23.6%','MEDIUM','RECTIFYING'),
  (6703,'ZG-2026-103',1002,'核查退回','欧盟电池法案声明缺少回收含量占比','HIGH','PENDING'),
  (6704,'ZG-2026-104',1002,'波动预警','范围二购电排放环比 +19.8%','LOW','RECTIFYING'),
  (6705,'ZG-2026-105',1003,'初审退回','DAP出口批次未上传海运提单','MEDIUM','PENDING'),
  (6706,'ZG-2026-106',1004,'核查退回','原铝锭PFC当量证据链不完整','HIGH','RECTIFYING'),
  (6707,'ZG-2026-107',1005,'波动预警','电弧炉电力单耗异常','MEDIUM','PENDING'),
  (6708,'ZG-2026-108',1006,'初审退回','水泥出口批次袋装破损率数据缺失','LOW','RECTIFYING'),
  (6709,'ZG-2026-109',1007,'核查退回','发电煤耗与建标值偏差较大','HIGH','PENDING'),
  (6710,'ZG-2026-110',1008,'波动预警','煤气化原煤硫分波动超阈值','MEDIUM','RECTIFYING'),
  (6711,'ZG-2026-111',1010,'核查退回','NCM811前驱体镍钴产地凭证缺失','HIGH','PENDING'),
  (6712,'ZG-2026-112',1011,'初审退回','氧化铝上游隐含碳出处不清晰','MEDIUM','RECTIFYING'),
  (6713,'ZG-2026-113',1013,'波动预警','磷酸一铵蒸汽单耗异常','LOW','PENDING'),
  (6714,'ZG-2026-114',1014,'初审退回','出口韩国精煤微量元素检测单缺项','MEDIUM','PENDING'),
  (6715,'ZG-2026-115',1002,'核查退回','美国TSCA重金属声明缺英文检测单','HIGH','RECTIFYING'),
  (6716,'ZG-2026-116',1004,'波动预警','阳极效应频率环比 +18.2%','MEDIUM','PENDING'),
  (6717,'ZG-2026-117',1006,'核查退回','澳洲水泥氯离子指标复核不通过','HIGH','PENDING'),
  (6718,'ZG-2026-118',1008,'初审退回','新加坡灰氢纯度证书未加盖公章','LOW','RECTIFYING'),
  (6719,'ZG-2026-119',1010,'波动预警','前驱体水分指标波动','MEDIUM','PENDING'),
  (6720,'ZG-2026-120',1014,'核查退回','精煤出口批次发热量复核偏差','HIGH','RECTIFYING');

INSERT INTO `ent_rectify_budget` (`id`,`issue_id`,`cat`,`basis`,`qty`,`unit`,`price`,`amount`) VALUES
  (6801,6701,'检测费','整改措施1：数量×单价',2,'点位',3300.00,6600.00),
  (6802,6701,'培训费','整改措施2：数量×单价',3,'人天',4200.00,12600.00),
  (6803,6702,'第三方服务','整改措施1：数量×单价',3,'批次',4600.00,13800.00),
  (6804,6702,'设备改造','整改措施2：数量×单价',4,'项',5500.00,22000.00),
  (6805,6702,'检测费','整改措施3：数量×单价',5,'点位',6400.00,32000.00),
  (6806,6703,'培训费','整改措施1：数量×单价',4,'人天',5900.00,23600.00),
  (6807,6704,'第三方服务','整改措施1：数量×单价',5,'批次',7200.00,36000.00),
  (6808,6704,'设备改造','整改措施2：数量×单价',6,'项',8100.00,48600.00),
  (6809,6705,'检测费','整改措施1：数量×单价',6,'点位',8500.00,51000.00),
  (6810,6705,'培训费','整改措施2：数量×单价',1,'人天',9400.00,9400.00),
  (6811,6705,'第三方服务','整改措施3：数量×单价',2,'批次',10300.00,20600.00),
  (6812,6706,'设备改造','整改措施1：数量×单价',1,'项',9800.00,9800.00),
  (6813,6707,'检测费','整改措施1：数量×单价',2,'点位',11100.00,22200.00),
  (6814,6707,'培训费','整改措施2：数量×单价',3,'人天',12000.00,36000.00),
  (6815,6708,'第三方服务','整改措施1：数量×单价',3,'批次',12400.00,37200.00),
  (6816,6708,'设备改造','整改措施2：数量×单价',4,'项',13300.00,53200.00),
  (6817,6708,'检测费','整改措施3：数量×单价',5,'点位',14200.00,71000.00),
  (6818,6709,'培训费','整改措施1：数量×单价',4,'人天',13700.00,54800.00),
  (6819,6710,'第三方服务','整改措施1：数量×单价',5,'批次',15000.00,75000.00),
  (6820,6710,'设备改造','整改措施2：数量×单价',6,'项',15900.00,95400.00),
  (6821,6711,'检测费','整改措施1：数量×单价',6,'点位',16300.00,97800.00),
  (6822,6711,'培训费','整改措施2：数量×单价',1,'人天',17200.00,17200.00),
  (6823,6711,'第三方服务','整改措施3：数量×单价',2,'批次',18100.00,36200.00),
  (6824,6712,'设备改造','整改措施1：数量×单价',1,'项',17600.00,17600.00),
  (6825,6713,'检测费','整改措施1：数量×单价',2,'点位',18900.00,37800.00),
  (6826,6713,'培训费','整改措施2：数量×单价',3,'人天',19800.00,59400.00),
  (6827,6714,'第三方服务','整改措施1：数量×单价',3,'批次',20200.00,60600.00),
  (6828,6714,'设备改造','整改措施2：数量×单价',4,'项',21100.00,84400.00),
  (6829,6714,'检测费','整改措施3：数量×单价',5,'点位',22000.00,110000.00),
  (6830,6715,'培训费','整改措施1：数量×单价',4,'人天',21500.00,86000.00),
  (6831,6716,'第三方服务','整改措施1：数量×单价',5,'批次',22800.00,114000.00),
  (6832,6716,'设备改造','整改措施2：数量×单价',6,'项',23700.00,142200.00),
  (6833,6717,'检测费','整改措施1：数量×单价',6,'点位',24100.00,144600.00),
  (6834,6717,'培训费','整改措施2：数量×单价',1,'人天',25000.00,25000.00),
  (6835,6717,'第三方服务','整改措施3：数量×单价',2,'批次',25900.00,51800.00),
  (6836,6718,'设备改造','整改措施1：数量×单价',1,'项',25400.00,25400.00),
  (6837,6719,'检测费','整改措施1：数量×单价',2,'点位',26700.00,53400.00),
  (6838,6719,'培训费','整改措施2：数量×单价',3,'人天',27600.00,82800.00),
  (6839,6720,'第三方服务','整改措施1：数量×单价',3,'批次',28000.00,84000.00),
  (6840,6720,'设备改造','整改措施2：数量×单价',4,'项',28900.00,115600.00),
  (6841,6720,'检测费','整改措施3：数量×单价',5,'点位',29800.00,149000.00);

-- ----------------------------------------------------------------------------
-- 10.15 国家级跨境互认与终审台账扩充：新增出口目的国扫码、终审待办、关税规则、黑名单
-- ----------------------------------------------------------------------------
INSERT INTO `nat_mutual_scan` (`passport_no`,`country`,`city`,`ip`,`verify_result`,`scan_time`) VALUES
  ('QN-PP-2026-0001','德国','东京','133.106.28.41','VERIFIED','2026-11-26 10:05:12'),
  ('QN-PP-2026-0002','韩国','釜山','61.101.87.14','VERIFIED','2026-11-26 13:42:30'),
  ('QN-PP-2026-0004','德国','大阪','219.107.45.9','VERIFIED','2026-11-25 16:18:44'),
  ('QN-PP-2026-0006','德国','法兰克福','88.70.213.55','VERIFIED','2026-11-27 08:10:26'),
  ('QN-PP-2026-0007','德国','慕尼黑','91.44.106.3','VERIFIED','2026-11-27 09:33:09'),
  ('QN-PP-2026-0008','美国','洛杉矶','104.28.32.71','VERIFIED','2026-11-26 22:41:07'),
  ('QN-PP-2026-0009','德国','横滨','153.142.21.88','VERIFIED','2026-11-25 12:25:51'),
  ('QN-PP-2026-0010','韩国','仁川','59.29.116.4','DISCREPANCY','2026-11-24 15:09:33'),
  ('QN-PP-2026-0011','荷兰','阿姆斯特丹','77.161.12.90','VERIFIED','2026-11-24 19:00:10'),
  ('QN-PP-2026-0013','法国','勒阿弗尔','90.43.77.112','VERIFIED','2026-11-23 10:30:45'),
  ('QN-PP-2026-0014','德国','不来梅','88.65.201.4','VERIFIED','2026-11-23 14:12:20'),
  ('QN-PP-2026-0015','新加坡','新加坡','119.56.221.65','VERIFIED','2026-11-22 08:44:38'),
  ('QN-PP-2026-0016','比利时','根特','81.82.99.16','VERIFIED','2026-11-22 17:21:57'),
  ('QN-PP-2026-0017','德国','汉堡','91.66.8.44','VERIFIED','2026-11-21 09:05:16'),
  ('QN-PP-2026-0018','意大利','米兰','93.32.140.7','DISCREPANCY','2026-11-21 18:40:02'),
  ('QN-PP-2026-0019','荷兰','鹿特丹','80.112.3.145','VERIFIED','2026-11-20 11:13:29'),
  ('QN-PP-2026-0022','西班牙','巴塞罗那','83.45.22.101','VERIFIED','2026-11-20 16:05:54'),
  ('QN-PP-2026-0023','阿联酋','杰贝阿里','94.200.121.32','VERIFIED','2026-11-19 09:28:55'),
  ('QN-PP-2026-0024','澳大利亚','墨尔本','1.132.18.210','VERIFIED','2026-11-19 20:06:08'),
  ('QN-PP-2026-0026','美国','纽约','104.16.90.100','VERIFIED','2026-11-19 16:49:33'),
  ('QN-PP-2026-0027','德国','名古屋','126.208.44.5','VERIFIED','2026-11-18 10:59:17'),
  ('QN-PP-2026-0028','韩国','蔚山','58.120.201.19','VERIFIED','2026-11-18 13:14:50'),
  ('QN-PP-2026-0029','瑞典','哥德堡','83.145.77.201','VERIFIED','2026-11-18 08:32:24'),
  ('QN-PP-2026-0030','德国','科隆','91.65.9.88','VERIFIED','2026-11-17 12:47:03'),
  ('QN-PP-2026-0032','阿联酋','迪拜','94.201.35.110','DISCREPANCY','2026-11-17 21:18:36'),
  ('QN-PP-2026-0034','越南','海防','113.161.72.14','VERIFIED','2026-11-17 07:20:11'),
  ('QN-PP-2026-0035','新加坡','新加坡','119.56.221.66','VERIFIED','2026-11-16 18:15:44'),
  ('QN-PP-2026-0036','德国','神户','114.181.91.3','VERIFIED','2026-11-16 11:03:29'),
  ('QN-PP-2026-0039','德国','法兰克福','88.70.213.101','VERIFIED','2026-11-16 09:41:17'),
  ('QN-PP-2026-0040','德国','斯图加特','88.64.147.200','VERIFIED','2026-11-15 14:56:02');
INSERT INTO `nat_final_issue` (`application_no`,`passport_no`,`org_id`,`ent_name`,`period`,`product_name`,`agency_conclusion`,`status`,`total_co2e`,`intensity`,`hash_chain_seq`,`verify_token`,`signer_name`,`issue_time`) VALUES
  ('SQ-2026-0001','QN-PP-2026-0001',1001,'贵州黔能矿业有限责任公司','2026-09','精煤（洗选产品）','PASSED','APPROVED',3700.0000,0.185000,401,'QNVT000001X7','周司长','2026-11-25 17:10:00'),
  ('SQ-2026-0002','QN-PP-2026-0002',1001,'贵州黔能矿业有限责任公司','2026-10','精煤（洗选产品）','PASSED','APPROVED',3700.0000,0.185000,402,'QNVT000002X7','周司长','2026-11-25 17:11:00'),
  ('SQ-2026-0006','QN-PP-2026-0006',1002,'贵州中伟新能源材料有限公司','2026-11','磷酸铁锂正极材料','PASSED','APPROVED',24160.0000,1.208000,403,'QNVT000006X7','周司长','2026-11-25 17:12:00'),
  ('SQ-2026-0009','QN-PP-2026-0009',1002,'贵州中伟新能源材料有限公司','2026-11','三元前驱体（NCM622）','PASSED','APPROVED',46000.0000,2.300000,404,'QNVT000009X7','周司长','2026-11-25 17:13:00'),
  ('SQ-2026-0013','QN-PP-2026-0013',1003,'贵州磷化集团有限责任公司','2026-09','磷酸二铵（DAP）','PASSED','APPROVED',18800.0000,0.940000,405,'QNVT000013X7','周司长','2026-11-25 17:14:00'),
  ('SQ-2026-0016','QN-PP-2026-0016',1004,'贵州广铝铝业有限公司','2026-09','原铝锭','PASSED','APPROVED',18300.0000,0.915000,406,'QNVT000016X7','周司长','2026-11-25 17:15:00'),
  ('SQ-2026-0021','QN-PP-2026-0021',1005,'首钢贵阳特殊钢有限责任公司','2026-11','优特钢棒材','PASSED','APPROVED',12700.0000,0.635000,407,'QNVT000021X7','周司长','2026-11-25 17:16:00'),
  ('SQ-2026-0023','QN-PP-2026-0023',1006,'贵州水城水泥股份有限公司','2026-09','P.O 42.5 水泥','PASSED','APPROVED',13000.0000,0.650000,408,'QNVT000023X7','周司长','2026-11-25 17:17:00'),
  ('SQ-2026-0029','QN-PP-2026-0029',1008,'贵州新氢能科技有限公司','2026-09','高纯灰氢','PASSED','APPROVED',220000.0000,11.000000,409,'QNVT000029X7','周司长','2026-11-25 17:18:00'),
  ('SQ-2026-0033','QN-PP-2026-0033',1010,'贵州振华新材料股份有限公司','2026-10','三元前驱体（NCM811）','PASSED','APPROVED',52000.0000,2.600000,410,'QNVT000033X7','周司长','2026-11-25 17:19:00'),
  ('SQ-2026-0039','QN-PP-2026-0039',1011,'遵义铝业股份有限公司','2026-10','原铝锭','PASSED','APPROVED',18000.0000,0.900000,411,'QNVT000039X7','周司长','2026-11-25 17:20:00'),
  ('SQ-2026-0042','QN-PP-2026-0042',1013,'贵州开磷化肥有限公司','2026-11','磷酸一铵（MAP）','PASSED','APPROVED',12800.0000,0.640000,412,'QNVT000042X7','周司长','2026-11-25 17:21:00'),
  ('SQ-2026-0047','QN-PP-2026-0047',1002,'贵州中伟新能源材料有限公司','2026-10','三元前驱体（NCM622）','PASSED','APPROVED',46000.0000,2.300000,413,'QNVT000047X7','周司长','2026-11-25 17:22:00'),
  ('SQ-2026-0055','QN-PP-2026-0055',1006,'贵州水城水泥股份有限公司','2026-09','P.O 42.5 水泥','PASSED','APPROVED',13000.0000,0.650000,414,'QNVT000055X7','周司长','2026-11-25 17:23:00'),
  ('SQ-2026-0057','QN-PP-2026-0057',1010,'贵州振华新材料股份有限公司','2026-11','三元前驱体（NCM811）','PASSED','APPROVED',52000.0000,2.600000,415,'QNVT000057X7','周司长','2026-11-25 17:24:00'),
  ('SQ-2026-0020',NULL,1005,'首钢贵阳特殊钢有限责任公司','2026-10','优特钢棒材',NULL,'PENDING',1840.0000,0.638900,NULL,NULL,NULL,NULL),
  ('SQ-2026-0050',NULL,1003,'贵州磷化集团有限责任公司','2026-10','饲料级磷酸氢钙',NULL,'PENDING',14400.0000,0.720000,NULL,NULL,NULL,NULL);
INSERT INTO `nat_tariff_rule` (`industry`,`product_scope`,`tariff_rate`,`free_allowance`,`effective_from`,`note`,`status`) VALUES
  ('钢铁','焊管、无缝钢管及镀层板（CN 7304-7308）', 87.27, 97.50, '2026-01-01', '钢铁深加工产品同等纳入 CBAM 过渡期测算', 'ACTIVE'),
  ('铝','再生铝及铝型材（CN 7604-7607）', 87.27, 97.50, '2026-01-01', '间接排放核算范围以欧盟 2026 年最新指南为准', 'ACTIVE'),
  ('化肥','复合肥及硝酸类产品（CN 3102-3105）', 87.27, 96.00, '2026-01-01', '出口东南亚、中东市场可套用相近核算口径', 'ACTIVE'),
  ('水泥','特种水泥及白水泥（CN 2523）', 87.27, 97.50, '2026-01-01', '出口澳洲市场需同步申报熟料系数', 'ACTIVE'),
  ('电力','自备电厂并网电量（转售欧盟 PPA）', 87.27, 0.00, '2026-01-01', '绿电 PPA 与 GO 证书可抵扣部分隐含碳', 'ACTIVE');
INSERT INTO `nat_blacklist` (`ent_name`,`org_id`,`reason`,`severity`,`penalty_status`,`source`,`evidence_no`) VALUES
  ('贵州某再生金属加工有限公司', NULL, '对欧盟出口申报的再生铝掺兑比例与核算边界不符，被欧盟海关协查退回', 'HIGH', 'FROZEN', '海关协查', 'EV-2026-1023'),
  ('贵州某能源贸易有限公司', NULL, '出口申报中一度混用旧版电网排放因子，致跨境碳关税测算偏低', 'MEDIUM', 'OBSERVING', '数据核查', 'EV-2026-1058');


-- ----------------------------------------------------------------------------
-- 10.16 平台仿真数据：文件/通知/审计/哈希链/监控/API/验真/AI/OCR
-- ----------------------------------------------------------------------------
-- 10.16.1 文件表（含化验单扫描件、报告 PDF、数据包 ZIP、护照 PDF/二维码）
INSERT INTO `sys_file` (`id`,`org_id`,`user_id`,`file_name`,`file_path`,`file_type`,`file_size`,`md5`,`storage_type`,`bucket`,`biz_type`,`biz_id`,`create_time`,`deleted`) VALUES
  (7001,1001,4,'LAB-2026-1001.jpg','/upload/lab/2026/LAB-2026-1001.jpg','IMAGE',180000,'437349504C95765E3ECCC858ECE4D978','LOCAL',NULL,'LAB_REPORT',4001,'2026-09-03 09:00:00',0),
  (7002,1001,4,'LAB-2026-1002.jpg','/upload/lab/2026/LAB-2026-1002.jpg','IMAGE',187713,'FCBD2CA6BE3ED05343E615B9EFD12292','LOCAL',NULL,'LAB_REPORT',4002,'2026-09-06 09:00:00',0),
  (7003,1002,6,'LAB-2026-1003.jpg','/upload/lab/2026/LAB-2026-1003.jpg','IMAGE',195426,'8AB26B36B754002E4EB729A7E1EBCB73','LOCAL',NULL,'LAB_REPORT',4003,'2026-09-11 09:00:00',0),
  (7004,1002,6,'LAB-2026-1004.jpg','/upload/lab/2026/LAB-2026-1004.jpg','IMAGE',203139,'427B8295A1BFBAD5527F67CC5BFFDD9D','LOCAL',NULL,'LAB_REPORT',4004,'2026-09-16 09:00:00',0),
  (7005,1002,6,'LAB-2026-1005.jpg','/upload/lab/2026/LAB-2026-1005.jpg','IMAGE',210852,'41817DF3792B824B28565F8E0E3D7BB6','LOCAL',NULL,'LAB_REPORT',4005,'2026-10-09 09:00:00',0),
  (7006,1003,6,'LAB-2026-1006.jpg','/upload/lab/2026/LAB-2026-1006.jpg','IMAGE',218565,'90ECFCF71C0934B6EE9821F8F4A0312B','LOCAL',NULL,'LAB_REPORT',4006,'2026-09-19 09:00:00',0),
  (7007,1003,6,'LAB-2026-1007.jpg','/upload/lab/2026/LAB-2026-1007.jpg','IMAGE',226278,'607B468F7CDCDCF9AB64DC96CAEAE81F','LOCAL',NULL,'LAB_REPORT',4007,'2026-10-13 09:00:00',0),
  (7008,1004,9,'LAB-2026-1008.jpg','/upload/lab/2026/LAB-2026-1008.jpg','IMAGE',233991,'7A024BBF6C3A9DE78E1C9072AE2C5F75','LOCAL',NULL,'LAB_REPORT',4008,'2026-09-26 09:00:00',0),
  (7009,1004,9,'LAB-2026-1009.jpg','/upload/lab/2026/LAB-2026-1009.jpg','IMAGE',241704,'AF7D058D9A7DD5A6EA3DDAC07EC58E29','LOCAL',NULL,'LAB_REPORT',4009,'2026-10-21 09:00:00',0),
  (7010,1005,10,'LAB-2026-1010.jpg','/upload/lab/2026/LAB-2026-1010.jpg','IMAGE',249417,'5B13884267ADF4F55DE82F5C773F27A5','LOCAL',NULL,'LAB_REPORT',4010,'2026-09-29 09:00:00',0),
  (7011,1006,11,'LAB-2026-1011.jpg','/upload/lab/2026/LAB-2026-1011.jpg','IMAGE',257130,'D64D8A6A2F1BE19021D81DB9AF1F8680','LOCAL',NULL,'LAB_REPORT',4011,'2026-10-06 09:00:00',0),
  (7012,1008,13,'LAB-2026-1012.jpg','/upload/lab/2026/LAB-2026-1012.jpg','IMAGE',264843,'FF484818153A835A8DD04C2E035388B5','LOCAL',NULL,'LAB_REPORT',4012,'2026-10-11 09:00:00',0),
  (7013,1010,14,'LAB-2026-1013.jpg','/upload/lab/2026/LAB-2026-1013.jpg','IMAGE',272556,'3A97CA049C188FCB016A6E5C188AD190','LOCAL',NULL,'LAB_REPORT',4013,'2026-10-15 09:00:00',0),
  (7014,1010,14,'LAB-2026-1014.jpg','/upload/lab/2026/LAB-2026-1014.jpg','IMAGE',280269,'87D700F6FD11980B498B9DCF89744500','LOCAL',NULL,'LAB_REPORT',4014,'2026-10-22 09:00:00',0),
  (7015,1011,15,'LAB-2026-1015.jpg','/upload/lab/2026/LAB-2026-1015.jpg','IMAGE',287982,'B6625D842CC7AA463F4193D05E74A42D','LOCAL',NULL,'LAB_REPORT',4015,'2026-10-19 09:00:00',0),
  (7016,1013,16,'LAB-2026-1016.jpg','/upload/lab/2026/LAB-2026-1016.jpg','IMAGE',295695,'6704A679470636097A2D0D8252DC9556','LOCAL',NULL,'LAB_REPORT',4016,'2026-10-09 09:00:00',0),
  (7017,1014,17,'LAB-2026-1017.jpg','/upload/lab/2026/LAB-2026-1017.jpg','IMAGE',303408,'79851AB0B21300DE86DC856B3A299D58','LOCAL',NULL,'LAB_REPORT',4017,'2026-10-07 09:00:00',0),
  (7018,1001,4,'LAB-2026-1018.jpg','/upload/lab/2026/LAB-2026-1018.jpg','IMAGE',311121,'4AF40EFCBC16273E7C3E2DDE4214DA7B','LOCAL',NULL,'LAB_REPORT',4018,'2026-10-16 09:00:00',0),
  (7019,1002,6,'LAB-2026-1019.jpg','/upload/lab/2026/LAB-2026-1019.jpg','IMAGE',318834,'69670DDF7B3A78CA3D705B045468CC4B','LOCAL',NULL,'LAB_REPORT',4019,'2026-10-26 09:00:00',0),
  (7020,1004,9,'LAB-2026-1020.jpg','/upload/lab/2026/LAB-2026-1020.jpg','IMAGE',326547,'F9456F6CABB7B70D80865AAA72CA70B2','LOCAL',NULL,'LAB_REPORT',4020,'2026-10-28 09:00:00',0),
  (7021,1005,10,'LAB-2026-1021.jpg','/upload/lab/2026/LAB-2026-1021.jpg','IMAGE',334260,'6BB994FA8BC1752377236B6C252E9574','LOCAL',NULL,'LAB_REPORT',4021,'2026-10-23 09:00:00',0),
  (7022,1006,11,'LAB-2026-1022.jpg','/upload/lab/2026/LAB-2026-1022.jpg','IMAGE',341973,'FBFA8B16BB8F0D5C131253339265E406','LOCAL',NULL,'LAB_REPORT',4022,'2026-10-27 09:00:00',0),
  (7023,1008,13,'LAB-2026-1023.jpg','/upload/lab/2026/LAB-2026-1023.jpg','IMAGE',349686,'731CF2F89639D588EAD14435F2358E2D','LOCAL',NULL,'LAB_REPORT',4023,'2026-10-29 09:00:00',0),
  (7024,1001,4,'LAB-2026-1024.jpg','/upload/lab/2026/LAB-2026-1024.jpg','IMAGE',357399,'2C5A38A9380F203BE2AD643FAF4346D6','LOCAL',NULL,'LAB_REPORT',4024,'2026-11-03 09:00:00',0),
  (7025,1002,6,'LAB-2026-1025.jpg','/upload/lab/2026/LAB-2026-1025.jpg','IMAGE',365112,'90A257D4CF286DCFAC8BC3BCAB9F5F98','LOCAL',NULL,'LAB_REPORT',4025,'2026-11-06 09:00:00',0),
  (7026,1001,4,'BG-2026-0001.pdf','/upload/report/2026/BG-2026-0001.pdf','PDF',450000,'AB92552CC25164487422426805E3425F','LOCAL',NULL,'REPORT_FILE',5301,'2026-09-08 18:00:00',0),
  (7027,1001,4,'BG-2026-0002.pdf','/upload/report/2026/BG-2026-0002.pdf','PDF',463201,'FC81716F7281EF6E9160E1122A9047A6','LOCAL',NULL,'REPORT_FILE',5302,'2026-09-08 18:00:00',0),
  (7028,1002,6,'BG-2026-0003.pdf','/upload/report/2026/BG-2026-0003.pdf','PDF',476402,'B67A01B228DC66EA8A136960D7CC5A3E','LOCAL',NULL,'REPORT_FILE',5303,'2026-09-15 18:00:00',0),
  (7029,1002,6,'BG-2026-0004.pdf','/upload/report/2026/BG-2026-0004.pdf','PDF',489603,'D50CB90FB26D0204CA412BB46F5E12D0','LOCAL',NULL,'REPORT_FILE',5304,'2026-09-16 18:00:00',0),
  (7030,1003,8,'BG-2026-0005.pdf','/upload/report/2026/BG-2026-0005.pdf','PDF',502804,'74DB4AF6F09AD2B019261344C33EDABF','LOCAL',NULL,'REPORT_FILE',5305,'2026-09-20 18:00:00',0),
  (7031,1004,9,'BG-2026-0006.pdf','/upload/report/2026/BG-2026-0006.pdf','PDF',516005,'12761708AEBBAE58406E828F23C1B9ED','LOCAL',NULL,'REPORT_FILE',5306,'2026-10-05 18:00:00',0),
  (7032,1005,10,'BG-2026-0007.pdf','/upload/report/2026/BG-2026-0007.pdf','PDF',529206,'BC4A641D3922D55D6F29E082FA431FD9','LOCAL',NULL,'REPORT_FILE',5307,'2026-10-06 18:00:00',0),
  (7033,1006,11,'BG-2026-0008.pdf','/upload/report/2026/BG-2026-0008.pdf','PDF',542407,'FC62E3635F867F82CFBA01F579BC88C8','LOCAL',NULL,'REPORT_FILE',5308,'2026-10-10 18:00:00',0),
  (7034,1008,13,'BG-2026-0009.pdf','/upload/report/2026/BG-2026-0009.pdf','PDF',555608,'868FB45C495D4402B0CE09EE4EDC6FF9','LOCAL',NULL,'REPORT_FILE',5309,'2026-10-12 18:00:00',0),
  (7035,1010,14,'BG-2026-0010.pdf','/upload/report/2026/BG-2026-0010.pdf','PDF',568809,'6254184FD79EEE7C136EBFF87F5CF6B6','LOCAL',NULL,'REPORT_FILE',5310,'2026-10-12 18:00:00',0),
  (7036,1011,15,'BG-2026-0011.pdf','/upload/report/2026/BG-2026-0011.pdf','PDF',582010,'0691290AFB071E1FDFEBCDB4433EB820','LOCAL',NULL,'REPORT_FILE',5311,'2026-11-01 18:00:00',0),
  (7037,1013,16,'BG-2026-0012.pdf','/upload/report/2026/BG-2026-0012.pdf','PDF',595211,'A3FF9F3931E8F63D09345D641D196AEE','LOCAL',NULL,'REPORT_FILE',5312,'2026-11-02 18:00:00',0),
  (7038,1014,17,'BG-2026-0013.pdf','/upload/report/2026/BG-2026-0013.pdf','PDF',608412,'0E8D61234805B6DFAE4B0E111EF846F6','LOCAL',NULL,'REPORT_FILE',5313,'2026-11-03 18:00:00',0),
  (7039,1002,6,'BG-2026-0014.pdf','/upload/report/2026/BG-2026-0014.pdf','PDF',621613,'189D28F2E431720FBAF77C63073E77EF','LOCAL',NULL,'REPORT_FILE',5314,'2026-10-18 18:00:00',0),
  (7040,1004,9,'BG-2026-0015.pdf','/upload/report/2026/BG-2026-0015.pdf','PDF',634814,'D1BD7F24956879612D707E68D6DEEA70','LOCAL',NULL,'REPORT_FILE',5315,'2026-10-25 18:00:00',0),
  (7041,1001,4,'DB-2026-0001.zip','/upload/package/2026/DB-2026-0001.zip','ZIP',2800000,'B4E0333E78786F7DFB6EBC7DEF92D2D4','LOCAL',NULL,'PACKAGE',5401,'2026-11-24 10:00:00',0),
  (7042,1001,4,'DB-2026-0002.zip','/upload/package/2026/DB-2026-0002.zip','ZIP',2841011,'3F7A4CEA4874EDE7B3F961554079BAEF','LOCAL',NULL,'PACKAGE',5402,'2026-11-24 10:00:00',0),
  (7043,1001,4,'DB-2026-0003.zip','/upload/package/2026/DB-2026-0003.zip','ZIP',2882022,'9EDDF9203DB61770CECDEF49508AA678','LOCAL',NULL,'PACKAGE',5403,'2026-11-24 10:00:00',0),
  (7044,1001,4,'DB-2026-0004.zip','/upload/package/2026/DB-2026-0004.zip','ZIP',2923033,'7B7DEE394AB3713B07DBB1E763F84C47','LOCAL',NULL,'PACKAGE',5404,'2026-11-24 10:00:00',0),
  (7045,1001,4,'DB-2026-0005.zip','/upload/package/2026/DB-2026-0005.zip','ZIP',2964044,'C61F442309CA5CA0D9FCAD89F302E71F','LOCAL',NULL,'PACKAGE',5405,'2026-11-24 10:00:00',0),
  (7046,1002,6,'DB-2026-0006.zip','/upload/package/2026/DB-2026-0006.zip','ZIP',3005055,'16599D2C081056F006876140ADA8EF3D','LOCAL',NULL,'PACKAGE',5406,'2026-11-24 10:00:00',0),
  (7047,1002,6,'DB-2026-0007.zip','/upload/package/2026/DB-2026-0007.zip','ZIP',3046066,'9170D41788E467DAE796B43EA5D74720','LOCAL',NULL,'PACKAGE',5407,'2026-11-24 10:00:00',0),
  (7048,1002,6,'DB-2026-0008.zip','/upload/package/2026/DB-2026-0008.zip','ZIP',3087077,'4558B9B23F86AF2600D60ABD78527F0F','LOCAL',NULL,'PACKAGE',5408,'2026-11-24 10:00:00',0),
  (7049,1002,6,'DB-2026-0009.zip','/upload/package/2026/DB-2026-0009.zip','ZIP',3128088,'3C9123EA026277C57D0FA86A49A894ED','LOCAL',NULL,'PACKAGE',5409,'2026-11-24 10:00:00',0),
  (7050,1002,6,'DB-2026-0010.zip','/upload/package/2026/DB-2026-0010.zip','ZIP',3169099,'715340B3D19C398AA7D11C2FA2FD986F','LOCAL',NULL,'PACKAGE',5410,'2026-11-24 10:00:00',0),
  (7051,1001,7,'QN-PP-2026-0001.pdf','/upload/passport/2026/QN-PP-2026-0001.pdf','PDF',660000,'E04E1B92FE7243D73755407A75A006E5','LOCAL',NULL,'PASSPORT_FILE',6001,'2026-11-25 17:00:00',0),
  (7052,1001,7,'QN-PP-2026-0002.pdf','/upload/passport/2026/QN-PP-2026-0002.pdf','PDF',669807,'915AF048B8F35D92ADEB5311052DAC67','LOCAL',NULL,'PASSPORT_FILE',6002,'2026-11-25 17:00:00',0),
  (7053,1001,7,'QN-PP-2026-0003.pdf','/upload/passport/2026/QN-PP-2026-0003.pdf','PDF',679614,'606D1D2E2E59B00DD84170C576BB3BAC','LOCAL',NULL,'PASSPORT_FILE',6003,'2026-11-25 17:00:00',0),
  (7054,1002,7,'QN-PP-2026-0004.pdf','/upload/passport/2026/QN-PP-2026-0004.pdf','PDF',689421,'B712DBFC9AACFDD9C2BEECD4BE069738','LOCAL',NULL,'PASSPORT_FILE',6004,'2026-11-25 17:00:00',0),
  (7055,1002,7,'QN-PP-2026-0005.pdf','/upload/passport/2026/QN-PP-2026-0005.pdf','PDF',699228,'2F7210531DDA2B9AA48B0FC479DC37E8','LOCAL',NULL,'PASSPORT_FILE',6005,'2026-11-25 17:00:00',0),
  (7056,1002,7,'QN-PP-2026-0006.pdf','/upload/passport/2026/QN-PP-2026-0006.pdf','PDF',709035,'8F1C8466299F837DFE30F318CD45610F','LOCAL',NULL,'PASSPORT_FILE',6006,'2026-11-25 17:00:00',0),
  (7057,1002,7,'QN-PP-2026-0007.pdf','/upload/passport/2026/QN-PP-2026-0007.pdf','PDF',718842,'CCF37DE6C8EA55ADAE5C253D2297799A','LOCAL',NULL,'PASSPORT_FILE',6007,'2026-11-25 17:00:00',0),
  (7058,1002,7,'QN-PP-2026-0008.pdf','/upload/passport/2026/QN-PP-2026-0008.pdf','PDF',728649,'E34EB47B4E7A1BE94437846F362C8E6E','LOCAL',NULL,'PASSPORT_FILE',6008,'2026-11-25 17:00:00',0),
  (7059,1001,7,'qr_QN-PP-2026-0001.png','/upload/passport/qr/qr_QN-PP-2026-0001.png','IMAGE',84000,'38E8D7A127CD2B430ACB1EAC9573744F','LOCAL',NULL,'PASSPORT_QR',6001,'2026-11-25 17:01:00',0),
  (7060,1001,7,'qr_QN-PP-2026-0002.png','/upload/passport/qr/qr_QN-PP-2026-0002.png','IMAGE',85024,'D9AEAF6ECD732D3172CE1DD2D79762A0','LOCAL',NULL,'PASSPORT_QR',6002,'2026-11-25 17:01:00',0);

-- 10.16.2 站内通知
INSERT INTO `sys_notification` (`id`,`user_id`,`biz_type`,`title`,`content`,`read_flag`,`read_time`,`create_time`) VALUES
  (7101,2,'REVIEW','数据包初审结果已出，请及时查看','您有一条数据包初审反馈，结论与整改口径见详情页。',0,NULL,'2026-11-01 00:00:00'),
  (7102,5,'INSPECTION','现场核查任务已派发，请做好迎检准备','省厅已向您派发现场核查任务，计划时间与路线以任务详情为准。',1,'2026-11-27 02:00:00','2026-11-02 01:00:00'),
  (7103,4,'PASSPORT','碳护照已签发，可在验真中心公开查验','您申请的碳护照已完成国家级签发，可通过防伪二维码进行公开验真。',1,'2026-11-27 03:00:00','2026-11-03 02:00:00'),
  (7104,6,'PACKAGE','出口数据包已进入第三方核查环节','您的出口合规数据包已进入第三方核查机构复核流程。',0,NULL,'2026-11-04 03:00:00'),
  (7105,8,'REVIEW','异常波动预警已触发，请核实活动数据','系统检测到活动数据异常波动，请点击进入预警中心核对。',1,'2026-11-27 05:00:00','2026-11-05 04:00:00'),
  (7106,9,'INSPECTION','整改事项已生成，请企业端确认措施与预算','针对核查退回事项已生成整改计划与预算预估，请确认后提交审批。',1,'2026-11-27 06:00:00','2026-11-06 05:00:00'),
  (7107,10,'PASSPORT','跨国扫码验真记录新增，请关注出口目的地','您的碳护照在境外海关扫码验真成功，详情见跨国互认台账。',0,NULL,'2026-11-07 06:00:00'),
  (7108,11,'PACKAGE','CBAM 关税规则已更新，请重新测算影响','国际碳关税规则已同步更新，请进入关税预警模块查看对企业影响。',1,'2026-11-27 08:00:00','2026-11-08 07:00:00'),
  (7109,12,'REVIEW','化验单 OCR 识别完成，请确认解析结果','化验单识别任务已完成，部分字段待人工确认。',1,'2026-11-27 09:00:00','2026-11-09 08:00:00'),
  (7110,13,'INSPECTION','出口物流轨迹已更新，请查看最新节点','出口班列与远洋运输轨迹已更新，最新到港节点可查。',0,NULL,'2026-11-10 09:00:00'),
  (7111,14,'PASSPORT','数据包初审结果已出，请及时查看','您有一条数据包初审反馈，结论与整改口径见详情页。',1,'2026-11-27 02:00:00','2026-11-11 10:00:00'),
  (7112,15,'PACKAGE','现场核查任务已派发，请做好迎检准备','省厅已向您派发现场核查任务，计划时间与路线以任务详情为准。',1,'2026-11-27 03:00:00','2026-11-12 11:00:00'),
  (7113,16,'REVIEW','碳护照已签发，可在验真中心公开查验','您申请的碳护照已完成国家级签发，可通过防伪二维码进行公开验真。',0,NULL,'2026-11-13 12:00:00'),
  (7114,17,'INSPECTION','出口数据包已进入第三方核查环节','您的出口合规数据包已进入第三方核查机构复核流程。',1,'2026-11-27 05:00:00','2026-11-14 13:00:00'),
  (7115,18,'PASSPORT','异常波动预警已触发，请核实活动数据','系统检测到活动数据异常波动，请点击进入预警中心核对。',1,'2026-11-27 06:00:00','2026-11-15 14:00:00'),
  (7116,7,'PACKAGE','整改事项已生成，请企业端确认措施与预算','针对核查退回事项已生成整改计划与预算预估，请确认后提交审批。',0,NULL,'2026-11-16 15:00:00'),
  (7117,3,'REVIEW','跨国扫码验真记录新增，请关注出口目的地','您的碳护照在境外海关扫码验真成功，详情见跨国互认台账。',1,'2026-11-27 08:00:00','2026-11-17 16:00:00'),
  (7118,2,'INSPECTION','CBAM 关税规则已更新，请重新测算影响','国际碳关税规则已同步更新，请进入关税预警模块查看对企业影响。',1,'2026-11-27 09:00:00','2026-11-18 17:00:00'),
  (7119,5,'PASSPORT','化验单 OCR 识别完成，请确认解析结果','化验单识别任务已完成，部分字段待人工确认。',0,NULL,'2026-11-19 18:00:00'),
  (7120,4,'PACKAGE','出口物流轨迹已更新，请查看最新节点','出口班列与远洋运输轨迹已更新，最新到港节点可查。',1,'2026-11-27 02:00:00','2026-11-20 19:00:00'),
  (7121,6,'REVIEW','数据包初审结果已出，请及时查看','您有一条数据包初审反馈，结论与整改口径见详情页。',1,'2026-11-27 03:00:00','2026-11-01 20:00:00'),
  (7122,8,'INSPECTION','现场核查任务已派发，请做好迎检准备','省厅已向您派发现场核查任务，计划时间与路线以任务详情为准。',0,NULL,'2026-11-02 21:00:00'),
  (7123,9,'PASSPORT','碳护照已签发，可在验真中心公开查验','您申请的碳护照已完成国家级签发，可通过防伪二维码进行公开验真。',1,'2026-11-27 05:00:00','2026-11-03 22:00:00'),
  (7124,10,'PACKAGE','出口数据包已进入第三方核查环节','您的出口合规数据包已进入第三方核查机构复核流程。',1,'2026-11-27 06:00:00','2026-11-04 23:00:00'),
  (7125,11,'REVIEW','异常波动预警已触发，请核实活动数据','系统检测到活动数据异常波动，请点击进入预警中心核对。',0,NULL,'2026-11-05 00:00:00'),
  (7126,12,'INSPECTION','整改事项已生成，请企业端确认措施与预算','针对核查退回事项已生成整改计划与预算预估，请确认后提交审批。',1,'2026-11-27 08:00:00','2026-11-06 01:00:00'),
  (7127,13,'PASSPORT','跨国扫码验真记录新增，请关注出口目的地','您的碳护照在境外海关扫码验真成功，详情见跨国互认台账。',1,'2026-11-27 09:00:00','2026-11-07 02:00:00'),
  (7128,14,'PACKAGE','CBAM 关税规则已更新，请重新测算影响','国际碳关税规则已同步更新，请进入关税预警模块查看对企业影响。',0,NULL,'2026-11-08 03:00:00'),
  (7129,15,'REVIEW','化验单 OCR 识别完成，请确认解析结果','化验单识别任务已完成，部分字段待人工确认。',1,'2026-11-27 02:00:00','2026-11-09 04:00:00'),
  (7130,16,'INSPECTION','出口物流轨迹已更新，请查看最新节点','出口班列与远洋运输轨迹已更新，最新到港节点可查。',1,'2026-11-27 03:00:00','2026-11-10 05:00:00'),
  (7131,17,'PASSPORT','数据包初审结果已出，请及时查看','您有一条数据包初审反馈，结论与整改口径见详情页。',0,NULL,'2026-11-11 06:00:00'),
  (7132,18,'PACKAGE','现场核查任务已派发，请做好迎检准备','省厅已向您派发现场核查任务，计划时间与路线以任务详情为准。',1,'2026-11-27 05:00:00','2026-11-12 07:00:00'),
  (7133,7,'REVIEW','碳护照已签发，可在验真中心公开查验','您申请的碳护照已完成国家级签发，可通过防伪二维码进行公开验真。',1,'2026-11-27 06:00:00','2026-11-13 08:00:00'),
  (7134,3,'INSPECTION','出口数据包已进入第三方核查环节','您的出口合规数据包已进入第三方核查机构复核流程。',0,NULL,'2026-11-14 09:00:00'),
  (7135,2,'PASSPORT','异常波动预警已触发，请核实活动数据','系统检测到活动数据异常波动，请点击进入预警中心核对。',1,'2026-11-27 08:00:00','2026-11-15 10:00:00'),
  (7136,5,'PACKAGE','整改事项已生成，请企业端确认措施与预算','针对核查退回事项已生成整改计划与预算预估，请确认后提交审批。',1,'2026-11-27 09:00:00','2026-11-16 11:00:00'),
  (7137,4,'REVIEW','跨国扫码验真记录新增，请关注出口目的地','您的碳护照在境外海关扫码验真成功，详情见跨国互认台账。',0,NULL,'2026-11-17 12:00:00'),
  (7138,6,'INSPECTION','CBAM 关税规则已更新，请重新测算影响','国际碳关税规则已同步更新，请进入关税预警模块查看对企业影响。',1,'2026-11-27 02:00:00','2026-11-18 13:00:00'),
  (7139,8,'PASSPORT','化验单 OCR 识别完成，请确认解析结果','化验单识别任务已完成，部分字段待人工确认。',1,'2026-11-27 03:00:00','2026-11-19 14:00:00'),
  (7140,9,'PACKAGE','出口物流轨迹已更新，请查看最新节点','出口班列与远洋运输轨迹已更新，最新到港节点可查。',0,NULL,'2026-11-20 15:00:00'),
  (7141,10,'REVIEW','数据包初审结果已出，请及时查看','您有一条数据包初审反馈，结论与整改口径见详情页。',1,'2026-11-27 05:00:00','2026-11-01 16:00:00'),
  (7142,11,'INSPECTION','现场核查任务已派发，请做好迎检准备','省厅已向您派发现场核查任务，计划时间与路线以任务详情为准。',1,'2026-11-27 06:00:00','2026-11-02 17:00:00'),
  (7143,12,'PASSPORT','碳护照已签发，可在验真中心公开查验','您申请的碳护照已完成国家级签发，可通过防伪二维码进行公开验真。',0,NULL,'2026-11-03 18:00:00'),
  (7144,13,'PACKAGE','出口数据包已进入第三方核查环节','您的出口合规数据包已进入第三方核查机构复核流程。',1,'2026-11-27 08:00:00','2026-11-04 19:00:00'),
  (7145,14,'REVIEW','异常波动预警已触发，请核实活动数据','系统检测到活动数据异常波动，请点击进入预警中心核对。',1,'2026-11-27 09:00:00','2026-11-05 20:00:00'),
  (7146,15,'INSPECTION','整改事项已生成，请企业端确认措施与预算','针对核查退回事项已生成整改计划与预算预估，请确认后提交审批。',0,NULL,'2026-11-06 21:00:00'),
  (7147,16,'PASSPORT','跨国扫码验真记录新增，请关注出口目的地','您的碳护照在境外海关扫码验真成功，详情见跨国互认台账。',1,'2026-11-27 02:00:00','2026-11-07 22:00:00'),
  (7148,17,'PACKAGE','CBAM 关税规则已更新，请重新测算影响','国际碳关税规则已同步更新，请进入关税预警模块查看对企业影响。',1,'2026-11-27 03:00:00','2026-11-08 23:00:00'),
  (7149,18,'REVIEW','化验单 OCR 识别完成，请确认解析结果','化验单识别任务已完成，部分字段待人工确认。',0,NULL,'2026-11-09 00:00:00'),
  (7150,7,'INSPECTION','出口物流轨迹已更新，请查看最新节点','出口班列与远洋运输轨迹已更新，最新到港节点可查。',1,'2026-11-27 05:00:00','2026-11-10 01:00:00');

-- 10.16.3 全量审计日志
INSERT INTO `sys_audit_log` (`id`,`user_id`,`username`,`real_name`,`org_id`,`module`,`action`,`resource_type`,`resource_id`,`method`,`url`,`ip`,`user_agent`,`request_params`,`response_status`,`result`,`duration_ms`,`operate_time`) VALUES
  (7201,1,'u1','系统管理员',1,'AUTH','LOGIN','SYS_USER',5001,'GET','/api/auth/login','127.0.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',403,'FAIL',20,'2026-11-01 08:00:00'),
  (7202,2,'u2','李处长',1,'CARBON','EXPORT','CARBON_TASK',5002,'POST','/api/carbon/task/page','202.75.211.10','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',27,'2026-11-01 08:09:00'),
  (7203,3,'u3','陈主任',1,'PACKAGE','REVIEW','DATA_PACKAGE',5003,'PUT','/api/package/submit','202.75.211.21','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',34,'2026-11-01 08:18:00'),
  (7204,4,'u4','王总',1,'PASSPORT','ISSUE','PASSPORT_APPLICATION',5004,'DELETE','/api/passport/application/submit','222.86.10.88','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',41,'2026-11-01 08:27:00'),
  (7205,5,'u5','张副处',1,'RBAC','SUBMIT','REVIEW_TASK',5005,'GET','/api/review/task/audit','202.75.211.11','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',48,'2026-11-01 08:36:00'),
  (7206,6,'u6','赵厂',1,'REVIEW','UPDATE','INSPECTION_TASK',5006,'POST','/api/inspection/task/dispatch','222.86.10.90','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',55,'2026-11-01 08:45:00'),
  (7207,7,'u7','周司长',1,'INSPECTION','CHECKIN','SYS_ORG',5007,'PUT','/api/lab/ocr/parse','123.126.10.5','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',62,'2026-11-01 08:54:00'),
  (7208,8,'u8','何经理',1005,'OCR','SCAN','LAB_REPORT',5008,'DELETE','/api/sys/org','222.86.10.91','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',69,'2026-11-01 09:03:00'),
  (7209,9,'u9','周厂长',1006,'AI','VERIFY','CARBON_PASSPORT',5009,'GET','/api/passport/verify','222.86.10.92','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',76,'2026-11-01 09:12:00'),
  (7210,10,'u10','宋经理',1007,'AUTH','LOGIN','SYS_USER',5010,'POST','/api/auth/login','127.0.0.1','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',83,'2026-11-01 09:21:00'),
  (7211,11,'u11','石经理',1008,'CARBON','EXPORT','CARBON_TASK',5011,'PUT','/api/carbon/task/page','202.75.211.10','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',90,'2026-11-01 09:30:00'),
  (7212,12,'u12','黎总',1009,'PACKAGE','REVIEW','DATA_PACKAGE',5012,'DELETE','/api/package/submit','202.75.211.21','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',500,'FAIL',97,'2026-11-01 09:39:00'),
  (7213,13,'u13','黄经理',1010,'PASSPORT','ISSUE','PASSPORT_APPLICATION',5013,'GET','/api/passport/application/submit','222.86.10.88','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',104,'2026-11-01 09:48:00'),
  (7214,14,'u14','郑经理',1011,'RBAC','SUBMIT','REVIEW_TASK',5014,'POST','/api/review/task/audit','202.75.211.11','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',111,'2026-11-01 09:57:00'),
  (7215,15,'u15','遵经理',1012,'REVIEW','UPDATE','INSPECTION_TASK',5015,'PUT','/api/inspection/task/dispatch','222.86.10.90','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',118,'2026-11-01 10:06:00'),
  (7216,16,'u16','开经理',1001,'INSPECTION','CHECKIN','SYS_ORG',5016,'DELETE','/api/lab/ocr/parse','123.126.10.5','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',125,'2026-11-01 10:15:00'),
  (7217,17,'u17','精经理',1002,'OCR','SCAN','LAB_REPORT',5017,'GET','/api/sys/org','222.86.10.91','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',132,'2026-11-01 10:24:00'),
  (7218,18,'u18','刘科长',11,'AI','VERIFY','CARBON_PASSPORT',5018,'POST','/api/passport/verify','222.86.10.92','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',403,'FAIL',139,'2026-11-01 10:33:00'),
  (7219,1,'u1','系统管理员',1,'AUTH','LOGIN','SYS_USER',5019,'PUT','/api/auth/login','127.0.0.1','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',146,'2026-11-01 10:42:00'),
  (7220,2,'u2','李处长',1,'CARBON','EXPORT','CARBON_TASK',5020,'DELETE','/api/carbon/task/page','202.75.211.10','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',153,'2026-11-01 10:51:00'),
  (7221,3,'u3','陈主任',1,'PACKAGE','REVIEW','DATA_PACKAGE',5021,'GET','/api/package/submit','202.75.211.21','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',160,'2026-11-01 11:00:00'),
  (7222,4,'u4','王总',1,'PASSPORT','ISSUE','PASSPORT_APPLICATION',5022,'POST','/api/passport/application/submit','222.86.10.88','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',167,'2026-11-01 11:09:00'),
  (7223,5,'u5','张副处',1,'RBAC','SUBMIT','REVIEW_TASK',5023,'PUT','/api/review/task/audit','202.75.211.11','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',500,'FAIL',174,'2026-11-01 11:18:00'),
  (7224,6,'u6','赵厂',1,'REVIEW','UPDATE','INSPECTION_TASK',5024,'DELETE','/api/inspection/task/dispatch','222.86.10.90','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',181,'2026-11-01 11:27:00'),
  (7225,7,'u7','周司长',1,'INSPECTION','CHECKIN','SYS_ORG',5025,'GET','/api/lab/ocr/parse','123.126.10.5','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',188,'2026-11-01 11:36:00'),
  (7226,8,'u8','何经理',1005,'OCR','SCAN','LAB_REPORT',5026,'POST','/api/sys/org','222.86.10.91','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',195,'2026-11-01 11:45:00'),
  (7227,9,'u9','周厂长',1006,'AI','VERIFY','CARBON_PASSPORT',5027,'PUT','/api/passport/verify','222.86.10.92','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',202,'2026-11-01 11:54:00'),
  (7228,10,'u10','宋经理',1007,'AUTH','LOGIN','SYS_USER',5028,'DELETE','/api/auth/login','127.0.0.1','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',209,'2026-11-01 12:03:00'),
  (7229,11,'u11','石经理',1008,'CARBON','EXPORT','CARBON_TASK',5029,'GET','/api/carbon/task/page','202.75.211.10','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',216,'2026-11-01 12:12:00'),
  (7230,12,'u12','黎总',1009,'PACKAGE','REVIEW','DATA_PACKAGE',5030,'POST','/api/package/submit','202.75.211.21','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',223,'2026-11-01 12:21:00'),
  (7231,13,'u13','黄经理',1010,'PASSPORT','ISSUE','PASSPORT_APPLICATION',5031,'PUT','/api/passport/application/submit','222.86.10.88','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',230,'2026-11-01 12:30:00'),
  (7232,14,'u14','郑经理',1011,'RBAC','SUBMIT','REVIEW_TASK',5032,'DELETE','/api/review/task/audit','202.75.211.11','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',237,'2026-11-01 12:39:00'),
  (7233,15,'u15','遵经理',1012,'REVIEW','UPDATE','INSPECTION_TASK',5033,'GET','/api/inspection/task/dispatch','222.86.10.90','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',244,'2026-11-01 12:48:00'),
  (7234,16,'u16','开经理',1001,'INSPECTION','CHECKIN','SYS_ORG',5034,'POST','/api/lab/ocr/parse','123.126.10.5','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',500,'FAIL',251,'2026-11-01 12:57:00'),
  (7235,17,'u17','精经理',1002,'OCR','SCAN','LAB_REPORT',5035,'PUT','/api/sys/org','222.86.10.91','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',403,'FAIL',258,'2026-11-01 13:06:00'),
  (7236,18,'u18','刘科长',11,'AI','VERIFY','CARBON_PASSPORT',5036,'DELETE','/api/passport/verify','222.86.10.92','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',265,'2026-11-01 13:15:00'),
  (7237,1,'u1','系统管理员',1,'AUTH','LOGIN','SYS_USER',5037,'GET','/api/auth/login','127.0.0.1','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',272,'2026-11-01 13:24:00'),
  (7238,2,'u2','李处长',1,'CARBON','EXPORT','CARBON_TASK',5038,'POST','/api/carbon/task/page','202.75.211.10','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',279,'2026-11-01 13:33:00'),
  (7239,3,'u3','陈主任',1,'PACKAGE','REVIEW','DATA_PACKAGE',5039,'PUT','/api/package/submit','202.75.211.21','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',286,'2026-11-01 13:42:00'),
  (7240,4,'u4','王总',1,'PASSPORT','ISSUE','PASSPORT_APPLICATION',5040,'DELETE','/api/passport/application/submit','222.86.10.88','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',293,'2026-11-01 13:51:00'),
  (7241,5,'u5','张副处',1,'RBAC','SUBMIT','REVIEW_TASK',5041,'GET','/api/review/task/audit','202.75.211.11','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',300,'2026-11-01 14:00:00'),
  (7242,6,'u6','赵厂',1,'REVIEW','UPDATE','INSPECTION_TASK',5042,'POST','/api/inspection/task/dispatch','222.86.10.90','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',307,'2026-11-01 14:09:00'),
  (7243,7,'u7','周司长',1,'INSPECTION','CHECKIN','SYS_ORG',5043,'PUT','/api/lab/ocr/parse','123.126.10.5','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',314,'2026-11-01 14:18:00'),
  (7244,8,'u8','何经理',1005,'OCR','SCAN','LAB_REPORT',5044,'DELETE','/api/sys/org','222.86.10.91','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',321,'2026-11-01 14:27:00'),
  (7245,9,'u9','周厂长',1006,'AI','VERIFY','CARBON_PASSPORT',5045,'GET','/api/passport/verify','222.86.10.92','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',500,'FAIL',328,'2026-11-01 14:36:00'),
  (7246,10,'u10','宋经理',1007,'AUTH','LOGIN','SYS_USER',5046,'POST','/api/auth/login','127.0.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',335,'2026-11-01 14:45:00'),
  (7247,11,'u11','石经理',1008,'CARBON','EXPORT','CARBON_TASK',5047,'PUT','/api/carbon/task/page','202.75.211.10','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',342,'2026-11-01 14:54:00'),
  (7248,12,'u12','黎总',1009,'PACKAGE','REVIEW','DATA_PACKAGE',5048,'DELETE','/api/package/submit','202.75.211.21','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',349,'2026-11-01 15:03:00'),
  (7249,13,'u13','黄经理',1010,'PASSPORT','ISSUE','PASSPORT_APPLICATION',5049,'GET','/api/passport/application/submit','222.86.10.88','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',356,'2026-11-01 15:12:00'),
  (7250,14,'u14','郑经理',1011,'RBAC','SUBMIT','REVIEW_TASK',5050,'POST','/api/review/task/audit','202.75.211.11','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',363,'2026-11-01 15:21:00'),
  (7251,15,'u15','遵经理',1012,'REVIEW','UPDATE','INSPECTION_TASK',5051,'PUT','/api/inspection/task/dispatch','222.86.10.90','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',370,'2026-11-01 15:30:00'),
  (7252,16,'u16','开经理',1001,'INSPECTION','CHECKIN','SYS_ORG',5052,'DELETE','/api/lab/ocr/parse','123.126.10.5','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',403,'FAIL',377,'2026-11-01 15:39:00'),
  (7253,17,'u17','精经理',1002,'OCR','SCAN','LAB_REPORT',5053,'GET','/api/sys/org','222.86.10.91','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',384,'2026-11-01 15:48:00'),
  (7254,18,'u18','刘科长',11,'AI','VERIFY','CARBON_PASSPORT',5054,'POST','/api/passport/verify','222.86.10.92','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',391,'2026-11-01 15:57:00'),
  (7255,1,'u1','系统管理员',1,'AUTH','LOGIN','SYS_USER',5055,'PUT','/api/auth/login','127.0.0.1','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',398,'2026-11-01 16:06:00'),
  (7256,2,'u2','李处长',1,'CARBON','EXPORT','CARBON_TASK',5056,'DELETE','/api/carbon/task/page','202.75.211.10','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',500,'FAIL',405,'2026-11-01 16:15:00'),
  (7257,3,'u3','陈主任',1,'PACKAGE','REVIEW','DATA_PACKAGE',5057,'GET','/api/package/submit','202.75.211.21','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',412,'2026-11-01 16:24:00'),
  (7258,4,'u4','王总',1,'PASSPORT','ISSUE','PASSPORT_APPLICATION',5058,'POST','/api/passport/application/submit','222.86.10.88','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',419,'2026-11-01 16:33:00'),
  (7259,5,'u5','张副处',1,'RBAC','SUBMIT','REVIEW_TASK',5059,'PUT','/api/review/task/audit','202.75.211.11','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',426,'2026-11-01 16:42:00'),
  (7260,6,'u6','赵厂',1,'REVIEW','UPDATE','INSPECTION_TASK',5060,'DELETE','/api/inspection/task/dispatch','222.86.10.90','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',433,'2026-11-01 16:51:00'),
  (7261,7,'u7','周司长',1,'INSPECTION','CHECKIN','SYS_ORG',5061,'GET','/api/lab/ocr/parse','123.126.10.5','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',440,'2026-11-01 17:00:00'),
  (7262,8,'u8','何经理',1005,'OCR','SCAN','LAB_REPORT',5062,'POST','/api/sys/org','222.86.10.91','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',447,'2026-11-01 17:09:00'),
  (7263,9,'u9','周厂长',1006,'AI','VERIFY','CARBON_PASSPORT',5063,'PUT','/api/passport/verify','222.86.10.92','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',454,'2026-11-01 17:18:00'),
  (7264,10,'u10','宋经理',1007,'AUTH','LOGIN','SYS_USER',5064,'DELETE','/api/auth/login','127.0.0.1','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',461,'2026-11-01 17:27:00'),
  (7265,11,'u11','石经理',1008,'CARBON','EXPORT','CARBON_TASK',5065,'GET','/api/carbon/task/page','202.75.211.10','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',468,'2026-11-01 17:36:00'),
  (7266,12,'u12','黎总',1009,'PACKAGE','REVIEW','DATA_PACKAGE',5066,'POST','/api/package/submit','202.75.211.21','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',475,'2026-11-01 17:45:00'),
  (7267,13,'u13','黄经理',1010,'PASSPORT','ISSUE','PASSPORT_APPLICATION',5067,'PUT','/api/passport/application/submit','222.86.10.88','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',500,'FAIL',482,'2026-11-01 17:54:00'),
  (7268,14,'u14','郑经理',1011,'RBAC','SUBMIT','REVIEW_TASK',5068,'DELETE','/api/review/task/audit','202.75.211.11','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',489,'2026-11-01 18:03:00'),
  (7269,15,'u15','遵经理',1012,'REVIEW','UPDATE','INSPECTION_TASK',5069,'GET','/api/inspection/task/dispatch','222.86.10.90','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',403,'FAIL',496,'2026-11-01 18:12:00'),
  (7270,16,'u16','开经理',1001,'INSPECTION','CHECKIN','SYS_ORG',5070,'POST','/api/lab/ocr/parse','123.126.10.5','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',503,'2026-11-01 18:21:00'),
  (7271,17,'u17','精经理',1002,'OCR','SCAN','LAB_REPORT',5071,'PUT','/api/sys/org','222.86.10.91','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',510,'2026-11-01 18:30:00'),
  (7272,18,'u18','刘科长',11,'AI','VERIFY','CARBON_PASSPORT',5072,'DELETE','/api/passport/verify','222.86.10.92','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',517,'2026-11-01 18:39:00'),
  (7273,1,'u1','系统管理员',1,'AUTH','LOGIN','SYS_USER',5073,'GET','/api/auth/login','127.0.0.1','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',524,'2026-11-01 18:48:00'),
  (7274,2,'u2','李处长',1,'CARBON','EXPORT','CARBON_TASK',5074,'POST','/api/carbon/task/page','202.75.211.10','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',531,'2026-11-01 18:57:00'),
  (7275,3,'u3','陈主任',1,'PACKAGE','REVIEW','DATA_PACKAGE',5075,'PUT','/api/package/submit','202.75.211.21','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',538,'2026-11-01 19:06:00'),
  (7276,4,'u4','王总',1,'PASSPORT','ISSUE','PASSPORT_APPLICATION',5076,'DELETE','/api/passport/application/submit','222.86.10.88','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',545,'2026-11-01 19:15:00'),
  (7277,5,'u5','张副处',1,'RBAC','SUBMIT','REVIEW_TASK',5077,'GET','/api/review/task/audit','202.75.211.11','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',552,'2026-11-01 19:24:00'),
  (7278,6,'u6','赵厂',1,'REVIEW','UPDATE','INSPECTION_TASK',5078,'POST','/api/inspection/task/dispatch','222.86.10.90','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',500,'FAIL',559,'2026-11-01 19:33:00'),
  (7279,7,'u7','周司长',1,'INSPECTION','CHECKIN','SYS_ORG',5079,'PUT','/api/lab/ocr/parse','123.126.10.5','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',566,'2026-11-01 19:42:00'),
  (7280,8,'u8','何经理',1005,'OCR','SCAN','LAB_REPORT',5080,'DELETE','/api/sys/org','222.86.10.91','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',573,'2026-11-01 19:51:00'),
  (7281,9,'u9','周厂长',1006,'AI','VERIFY','CARBON_PASSPORT',5081,'GET','/api/passport/verify','222.86.10.92','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',580,'2026-11-01 20:00:00'),
  (7282,10,'u10','宋经理',1007,'AUTH','LOGIN','SYS_USER',5082,'POST','/api/auth/login','127.0.0.1','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',587,'2026-11-01 20:09:00'),
  (7283,11,'u11','石经理',1008,'CARBON','EXPORT','CARBON_TASK',5083,'PUT','/api/carbon/task/page','202.75.211.10','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',594,'2026-11-01 20:18:00'),
  (7284,12,'u12','黎总',1009,'PACKAGE','REVIEW','DATA_PACKAGE',5084,'DELETE','/api/package/submit','202.75.211.21','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',601,'2026-11-01 20:27:00'),
  (7285,13,'u13','黄经理',1010,'PASSPORT','ISSUE','PASSPORT_APPLICATION',5085,'GET','/api/passport/application/submit','222.86.10.88','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',608,'2026-11-01 20:36:00'),
  (7286,14,'u14','郑经理',1011,'RBAC','SUBMIT','REVIEW_TASK',5086,'POST','/api/review/task/audit','202.75.211.11','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',403,'FAIL',615,'2026-11-01 20:45:00'),
  (7287,15,'u15','遵经理',1012,'REVIEW','UPDATE','INSPECTION_TASK',5087,'PUT','/api/inspection/task/dispatch','222.86.10.90','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',622,'2026-11-01 20:54:00'),
  (7288,16,'u16','开经理',1001,'INSPECTION','CHECKIN','SYS_ORG',5088,'DELETE','/api/lab/ocr/parse','123.126.10.5','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',629,'2026-11-01 21:03:00'),
  (7289,17,'u17','精经理',1002,'OCR','SCAN','LAB_REPORT',5089,'GET','/api/sys/org','222.86.10.91','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',500,'FAIL',636,'2026-11-01 21:12:00'),
  (7290,18,'u18','刘科长',11,'AI','VERIFY','CARBON_PASSPORT',5090,'POST','/api/passport/verify','222.86.10.92','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',643,'2026-11-01 21:21:00'),
  (7291,1,'u1','系统管理员',1,'AUTH','LOGIN','SYS_USER',5091,'PUT','/api/auth/login','127.0.0.1','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',650,'2026-11-01 21:30:00'),
  (7292,2,'u2','李处长',1,'CARBON','EXPORT','CARBON_TASK',5092,'DELETE','/api/carbon/task/page','202.75.211.10','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',657,'2026-11-01 21:39:00'),
  (7293,3,'u3','陈主任',1,'PACKAGE','REVIEW','DATA_PACKAGE',5093,'GET','/api/package/submit','202.75.211.21','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',664,'2026-11-01 21:48:00'),
  (7294,4,'u4','王总',1,'PASSPORT','ISSUE','PASSPORT_APPLICATION',5094,'POST','/api/passport/application/submit','222.86.10.88','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',671,'2026-11-01 21:57:00'),
  (7295,5,'u5','张副处',1,'RBAC','SUBMIT','REVIEW_TASK',5095,'PUT','/api/review/task/audit','202.75.211.11','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',678,'2026-11-01 22:06:00'),
  (7296,6,'u6','赵厂',1,'REVIEW','UPDATE','INSPECTION_TASK',5096,'DELETE','/api/inspection/task/dispatch','222.86.10.90','Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',685,'2026-11-01 22:15:00'),
  (7297,7,'u7','周司长',1,'INSPECTION','CHECKIN','SYS_ORG',5097,'GET','/api/lab/ocr/parse','123.126.10.5','Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/119.0 Safari/537.36','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',692,'2026-11-01 22:24:00'),
  (7298,8,'u8','何经理',1005,'OCR','SCAN','LAB_REPORT',5098,'POST','/api/sys/org','222.86.10.91','Mozilla/5.0 Edge/120.0 Windows NT 10.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',699,'2026-11-01 22:33:00'),
  (7299,9,'u9','周厂长',1006,'AI','VERIFY','CARBON_PASSPORT',5099,'PUT','/api/passport/verify','222.86.10.92','PostmanRuntime/7.36.0','{"page":1,"size":20,"source":"demo"}',200,'SUCCESS',706,'2026-11-01 22:42:00'),
  (7300,10,'u10','宋经理',1007,'AUTH','LOGIN','SYS_USER',5100,'DELETE','/api/auth/login','127.0.0.1','Mozilla/5.0 (Linux; Android 13) Mobile Safari/537.36','{"page":1,"size":20,"source":"demo"}',500,'FAIL',713,'2026-11-01 22:51:00');

-- 10.16.4 哈希链防篡改存证
INSERT INTO `sys_hash_chain` (`id`,`block_seq`,`prev_hash`,`data_hash`,`biz_type`,`biz_id`,`biz_no`,`payload_json`,`operator_id`,`create_time`) VALUES
  (7401,401,'0000000000000000000000000000000000000000000000000000000000000000','3289B2B93C72BA02802D9103542EC375489B3C17DC57EC383372ADA95FFA2293','PASSPORT',6001,'QN-PP-2026-0001','{"signer":"周司长","status":"VALID","total_co2e":7401000}',7,'2026-11-04 23:53:00'),
  (7402,402,'3289B2B93C72BA02802D9103542EC375489B3C17DC57EC383372ADA95FFA2293','0D5DF449CEF74BBF4F60CAEFB892B3B7652F3530B6E35D8FBF2F2EE26A47B9D1','PASSPORT',6002,'QN-PP-2026-0002','{"signer":"周司长","status":"VALID","total_co2e":7402000}',7,'2026-11-05 00:06:00'),
  (7403,403,'0D5DF449CEF74BBF4F60CAEFB892B3B7652F3530B6E35D8FBF2F2EE26A47B9D1','7CB6293283289C75CC65BE583EFCF3662E9068D446DC0788D8795F619104643A','PASSPORT',6004,'QN-PP-2026-0006','{"signer":"周司长","status":"VALID","total_co2e":7403000}',7,'2026-11-05 00:19:00'),
  (7404,404,'7CB6293283289C75CC65BE583EFCF3662E9068D446DC0788D8795F619104643A','1C155F0883578E64FB1CBDAAFCF07A8E0F301D300BDE8BA3952E37B93CD81CDD','PASSPORT',6007,'QN-PP-2026-0009','{"signer":"周司长","status":"VALID","total_co2e":7404000}',7,'2026-11-05 00:32:00'),
  (7405,405,'1C155F0883578E64FB1CBDAAFCF07A8E0F301D300BDE8BA3952E37B93CD81CDD','789F56A507667344BDB002E9DFB853FB8610261152ECB45E2741C906F1789A06','PASSPORT',6010,'QN-PP-2026-0013','{"signer":"周司长","status":"VALID","total_co2e":7405000}',7,'2026-11-05 00:45:00'),
  (7406,406,'789F56A507667344BDB002E9DFB853FB8610261152ECB45E2741C906F1789A06','E38B8A36EE10FF296F77CEC171A7DAA98598E1BCE6D4AC46DA77A68EB3951866','PASSPORT',6013,'QN-PP-2026-0016','{"signer":"周司长","status":"VALID","total_co2e":7406000}',7,'2026-11-05 00:58:00'),
  (7407,407,'E38B8A36EE10FF296F77CEC171A7DAA98598E1BCE6D4AC46DA77A68EB3951866','6763B906D76CB2659A1958E95588A44030BA3C25E0FE76979435B7F5F3EE4BC5','PASSPORT',6017,'QN-PP-2026-0021','{"signer":"周司长","status":"VALID","total_co2e":7407000}',7,'2026-11-05 01:11:00'),
  (7408,408,'6763B906D76CB2659A1958E95588A44030BA3C25E0FE76979435B7F5F3EE4BC5','43B91AD28DA03F5088F25264FB9E6ADB6CA01A83C7A1E1780CEF183CDEA2AB5D','PASSPORT',6019,'QN-PP-2026-0023','{"signer":"周司长","status":"VALID","total_co2e":7408000}',7,'2026-11-05 01:24:00'),
  (7409,409,'43B91AD28DA03F5088F25264FB9E6ADB6CA01A83C7A1E1780CEF183CDEA2AB5D','450C93FFB694ED765406E87F1A02335F0AF5191620DC49B37A16B2FDF5157236','PASSPORT',6024,'QN-PP-2026-0029','{"signer":"周司长","status":"VALID","total_co2e":7409000}',7,'2026-11-05 01:37:00'),
  (7410,410,'450C93FFB694ED765406E87F1A02335F0AF5191620DC49B37A16B2FDF5157236','44A96D6E977BC1B2572B00F7358156ECF18030AE3C33FC314FD0153655E8BA35','PASSPORT',6027,'QN-PP-2026-0033','{"signer":"周司长","status":"VALID","total_co2e":7410000}',7,'2026-11-05 01:50:00'),
  (7411,411,'44A96D6E977BC1B2572B00F7358156ECF18030AE3C33FC314FD0153655E8BA35','B1BEA899782CBB8B675E64921D348CB7EA61EF99AF8A7E2B741FD3AD028643E6','PASSPORT',6032,'QN-PP-2026-0039','{"signer":"周司长","status":"VALID","total_co2e":7411000}',7,'2026-11-05 02:03:00'),
  (7412,412,'B1BEA899782CBB8B675E64921D348CB7EA61EF99AF8A7E2B741FD3AD028643E6','F0857475F51064C45B9DE722FC67C2E288116CF19ACC283AEE87B311A41CE123','PASSPORT',6035,'QN-PP-2026-0042','{"signer":"周司长","status":"VALID","total_co2e":7412000}',7,'2026-11-05 02:16:00'),
  (7413,413,'F0857475F51064C45B9DE722FC67C2E288116CF19ACC283AEE87B311A41CE123','293F951499D754D1BCDE230AC603662143CA0A7B9D8D261FE44E39BD7E712620','PASSPORT',6038,'QN-PP-2026-0047','{"signer":"周司长","status":"VALID","total_co2e":7413000}',7,'2026-11-05 02:29:00'),
  (7414,414,'293F951499D754D1BCDE230AC603662143CA0A7B9D8D261FE44E39BD7E712620','32F8537C6FA51E9764863E83FDF20F943B851E50BA1BD341D73DF170390CF4F6','PASSPORT',6045,'QN-PP-2026-0055','{"signer":"周司长","status":"VALID","total_co2e":7414000}',7,'2026-11-05 02:42:00'),
  (7415,415,'32F8537C6FA51E9764863E83FDF20F943B851E50BA1BD341D73DF170390CF4F6','0BBB0F9690BB3379186870013C5D8E1A7519C8A77C9D45C28258A6297C47EA9C','PASSPORT',6046,'QN-PP-2026-0057','{"signer":"周司长","status":"VALID","total_co2e":7415000}',7,'2026-11-05 02:55:00'),
  (7416,416,'0BBB0F9690BB3379186870013C5D8E1A7519C8A77C9D45C28258A6297C47EA9C','D9583740E94693ECBB63654D9F31E8423ACE6DFF9462A75AF90CB9D77391C673','CARBON_REPORT',5301,'BG-2026-0001','{"report_no":"BG-2026-0001","status":"PUBLISHED"}',4,'2026-11-05 03:08:00'),
  (7417,417,'D9583740E94693ECBB63654D9F31E8423ACE6DFF9462A75AF90CB9D77391C673','3175743CA38152B003E479F8A2578A815385CE56A4D30FAE4AD7B0231063EB3A','PACKAGE',5402,'DB-2026-0002','{"package_no":"DB-2026-0002","encrypt_flag":1}',4,'2026-11-05 03:21:00'),
  (7418,418,'3175743CA38152B003E479F8A2578A815385CE56A4D30FAE4AD7B0231063EB3A','717D2430B7A23DACE2E81F79F479889FB01113BB633B4715B80D30D5A97BB3E8','CARBON_RESULT',5003,'HT-2026-0003','{"task_no":"HT-2026-0003","method":"ISO14067"}',2,'2026-11-05 03:34:00'),
  (7419,419,'717D2430B7A23DACE2E81F79F479889FB01113BB633B4715B80D30D5A97BB3E8','BF6AE8380AFE2C752BE593E829995FDC4FAA3B668F5F09B8E73590A1D59D5F37','CARBON_REPORT',5304,'BG-2026-0004','{"report_no":"BG-2026-0004","status":"PUBLISHED"}',4,'2026-11-05 03:47:00'),
  (7420,420,'BF6AE8380AFE2C752BE593E829995FDC4FAA3B668F5F09B8E73590A1D59D5F37','411A4B9FB188807E0EC224D72815706965A7A9D6C3C24F746A4D8C8A2A4A295E','PACKAGE',5405,'DB-2026-0005','{"package_no":"DB-2026-0005","encrypt_flag":1}',4,'2026-11-05 04:00:00'),
  (7421,421,'411A4B9FB188807E0EC224D72815706965A7A9D6C3C24F746A4D8C8A2A4A295E','6DEC1BAA4425C7F742A923B1152697826D09C29A4E5E9F5DA032E4319824022E','CARBON_RESULT',5006,'HT-2026-0006','{"task_no":"HT-2026-0006","method":"ISO14067"}',2,'2026-11-05 04:13:00'),
  (7422,422,'6DEC1BAA4425C7F742A923B1152697826D09C29A4E5E9F5DA032E4319824022E','48413F071B815E42317FD62B813C6A370F64DCF0373554FEDAB06EF2CEB6C259','CARBON_REPORT',5307,'BG-2026-0007','{"report_no":"BG-2026-0007","status":"PUBLISHED"}',4,'2026-11-05 04:26:00'),
  (7423,423,'48413F071B815E42317FD62B813C6A370F64DCF0373554FEDAB06EF2CEB6C259','52A85E1C2B297A0527EE9F1000DD5BA44365EAE4C610671EB5460CD0E7C7D541','PACKAGE',5408,'DB-2026-0008','{"package_no":"DB-2026-0008","encrypt_flag":1}',4,'2026-11-05 04:39:00'),
  (7424,424,'52A85E1C2B297A0527EE9F1000DD5BA44365EAE4C610671EB5460CD0E7C7D541','5D5AD7351AC0B27D20562257CABE27A4D8A75569EBCDF0D3E7ED4AC9AE79F1DD','CARBON_RESULT',5009,'HT-2026-0009','{"task_no":"HT-2026-0009","method":"ISO14067"}',2,'2026-11-05 04:52:00'),
  (7425,425,'5D5AD7351AC0B27D20562257CABE27A4D8A75569EBCDF0D3E7ED4AC9AE79F1DD','381E4E1F126826F1375347AC5912B83AAB23A89BBC2D4829A5DCF29F3A6C820F','CARBON_REPORT',5310,'BG-2026-0010','{"report_no":"BG-2026-0010","status":"PUBLISHED"}',4,'2026-11-05 05:05:00'),
  (7426,426,'381E4E1F126826F1375347AC5912B83AAB23A89BBC2D4829A5DCF29F3A6C820F','9D5FC18D792E941D9773CD4D918E4EFCC9A74818019E3608385956CD195752C4','PACKAGE',5411,'DB-2026-0011','{"package_no":"DB-2026-0011","encrypt_flag":1}',4,'2026-11-05 05:18:00'),
  (7427,427,'9D5FC18D792E941D9773CD4D918E4EFCC9A74818019E3608385956CD195752C4','C49AE2BA256B0043348C094211C83D829CA048A9CC2D0208415AA6961BD4BFEA','CARBON_RESULT',5012,'HT-2026-0012','{"task_no":"HT-2026-0012","method":"ISO14067"}',2,'2026-11-05 05:31:00'),
  (7428,428,'C49AE2BA256B0043348C094211C83D829CA048A9CC2D0208415AA6961BD4BFEA','B8D953375FDD36A6CF80D9191B6AAEF7B34D5C5DA6A38752CE0D90FB9C539A6E','CARBON_REPORT',5313,'BG-2026-0013','{"report_no":"BG-2026-0013","status":"PUBLISHED"}',4,'2026-11-05 05:44:00'),
  (7429,429,'B8D953375FDD36A6CF80D9191B6AAEF7B34D5C5DA6A38752CE0D90FB9C539A6E','234F114F545D4D75E271D668A0BA7C46EB51F5B595BE17A28CAF89AEDA292B42','PACKAGE',5414,'DB-2026-0014','{"package_no":"DB-2026-0014","encrypt_flag":1}',4,'2026-11-05 05:57:00'),
  (7430,430,'234F114F545D4D75E271D668A0BA7C46EB51F5B595BE17A28CAF89AEDA292B42','3C43D3045C0523FD7B8C4BCE2231411E580879A42657394BD211957CF8B30928','CARBON_RESULT',5015,'HT-2026-0015','{"task_no":"HT-2026-0015","method":"ISO14067"}',2,'2026-11-05 06:10:00'),
  (7431,431,'3C43D3045C0523FD7B8C4BCE2231411E580879A42657394BD211957CF8B30928','EF7C96C7757141C6BE83F4D2D1FFDA98959E127D431B77C243E0E77175D0AD21','CARBON_REPORT',5301,'BG-2026-0001','{"report_no":"BG-2026-0001","status":"PUBLISHED"}',4,'2026-11-05 06:23:00'),
  (7432,432,'EF7C96C7757141C6BE83F4D2D1FFDA98959E127D431B77C243E0E77175D0AD21','9892490F80914169F70F247EA94BC0056FE8D48FCC5C11ACBBBAFF71758A88B6','PACKAGE',5402,'DB-2026-0002','{"package_no":"DB-2026-0002","encrypt_flag":1}',4,'2026-11-05 06:36:00'),
  (7433,433,'9892490F80914169F70F247EA94BC0056FE8D48FCC5C11ACBBBAFF71758A88B6','EC99D8F27950084E6F62BEE64FF6DEAE620B6786C45B9DC1201685021CC1F337','CARBON_RESULT',5003,'HT-2026-0003','{"task_no":"HT-2026-0003","method":"ISO14067"}',2,'2026-11-05 06:49:00'),
  (7434,434,'EC99D8F27950084E6F62BEE64FF6DEAE620B6786C45B9DC1201685021CC1F337','57481C6E4C3A217ACDB3F0F5B14CE6368E2516CDDB4769E18484E1F13B60D688','CARBON_REPORT',5304,'BG-2026-0004','{"report_no":"BG-2026-0004","status":"PUBLISHED"}',4,'2026-11-05 07:02:00'),
  (7435,435,'57481C6E4C3A217ACDB3F0F5B14CE6368E2516CDDB4769E18484E1F13B60D688','410EA2A00DF657AF738E6EA9BF7DCB8E9909DE3175E4D2AFA3FA76C43F63D126','PACKAGE',5405,'DB-2026-0005','{"package_no":"DB-2026-0005","encrypt_flag":1}',4,'2026-11-05 07:15:00'),
  (7436,436,'410EA2A00DF657AF738E6EA9BF7DCB8E9909DE3175E4D2AFA3FA76C43F63D126','AA659D1BBCC3A3123CF4652F26B4F48B84348E5C79C81CA988E05E2B7BB7EE17','CARBON_RESULT',5006,'HT-2026-0006','{"task_no":"HT-2026-0006","method":"ISO14067"}',2,'2026-11-05 07:28:00'),
  (7437,437,'AA659D1BBCC3A3123CF4652F26B4F48B84348E5C79C81CA988E05E2B7BB7EE17','2350D5E6E3BE15D5A0DC96EAABE585A473FDFA605298BC9C559389AC5DF715AC','CARBON_REPORT',5307,'BG-2026-0007','{"report_no":"BG-2026-0007","status":"PUBLISHED"}',4,'2026-11-05 07:41:00'),
  (7438,438,'2350D5E6E3BE15D5A0DC96EAABE585A473FDFA605298BC9C559389AC5DF715AC','3614DDD55D17C625D25C39ABE04949E3B0C057E998C9A294C649BC7D17E95DE2','PACKAGE',5408,'DB-2026-0008','{"package_no":"DB-2026-0008","encrypt_flag":1}',4,'2026-11-05 07:54:00'),
  (7439,439,'3614DDD55D17C625D25C39ABE04949E3B0C057E998C9A294C649BC7D17E95DE2','5BFB68DD138C27B27A9B435983963475198B59027D77019348D54356C3A57BA3','CARBON_RESULT',5009,'HT-2026-0009','{"task_no":"HT-2026-0009","method":"ISO14067"}',2,'2026-11-05 08:07:00'),
  (7440,440,'5BFB68DD138C27B27A9B435983963475198B59027D77019348D54356C3A57BA3','F423C669A6E9EF6D30D08705ACF20502869C78D4DF89870638CC54371C7400C5','CARBON_REPORT',5310,'BG-2026-0010','{"report_no":"BG-2026-0010","status":"PUBLISHED"}',4,'2026-11-05 08:20:00'),
  (7441,441,'F423C669A6E9EF6D30D08705ACF20502869C78D4DF89870638CC54371C7400C5','759ADD32F6FE916F71A0E565B9B03B0D61805DEEEEFB5F240D6262217D914952','PACKAGE',5411,'DB-2026-0011','{"package_no":"DB-2026-0011","encrypt_flag":1}',4,'2026-11-05 08:33:00'),
  (7442,442,'759ADD32F6FE916F71A0E565B9B03B0D61805DEEEEFB5F240D6262217D914952','70326BA7CA155D636EFC846709C2D8AC8DCFC2048E4322E00EFD2E32C814E131','CARBON_RESULT',5012,'HT-2026-0012','{"task_no":"HT-2026-0012","method":"ISO14067"}',2,'2026-11-05 08:46:00'),
  (7443,443,'70326BA7CA155D636EFC846709C2D8AC8DCFC2048E4322E00EFD2E32C814E131','FE1C1EC15FA939EF6BF85206A823EDB9BC6A742B86DC5F97128F17386B20E75B','CARBON_REPORT',5313,'BG-2026-0013','{"report_no":"BG-2026-0013","status":"PUBLISHED"}',4,'2026-11-05 08:59:00'),
  (7444,444,'FE1C1EC15FA939EF6BF85206A823EDB9BC6A742B86DC5F97128F17386B20E75B','1B214E332F350439424CA1B1ED856AA0B7035271F4B2703F8290EB8D64E460B7','PACKAGE',5414,'DB-2026-0014','{"package_no":"DB-2026-0014","encrypt_flag":1}',4,'2026-11-05 09:12:00'),
  (7445,445,'1B214E332F350439424CA1B1ED856AA0B7035271F4B2703F8290EB8D64E460B7','139A087AD89D22796937150270D477662EEB18547A39ECA22D0E4EFF8D7AF350','CARBON_RESULT',5015,'HT-2026-0015','{"task_no":"HT-2026-0015","method":"ISO14067"}',2,'2026-11-05 09:25:00'),
  (7446,446,'139A087AD89D22796937150270D477662EEB18547A39ECA22D0E4EFF8D7AF350','42E3BE55D879E19634EFB8C5359BFE18701C7DFA9EA47F85E7A8BA11CAF9C806','CARBON_REPORT',5301,'BG-2026-0001','{"report_no":"BG-2026-0001","status":"PUBLISHED"}',4,'2026-11-05 09:38:00'),
  (7447,447,'42E3BE55D879E19634EFB8C5359BFE18701C7DFA9EA47F85E7A8BA11CAF9C806','B5C066801C255017CF07C5967F5BFBEB8F725A3B9E3205FC4A85DB2CC7453150','PACKAGE',5402,'DB-2026-0002','{"package_no":"DB-2026-0002","encrypt_flag":1}',4,'2026-11-05 09:51:00'),
  (7448,448,'B5C066801C255017CF07C5967F5BFBEB8F725A3B9E3205FC4A85DB2CC7453150','2D05076AF706719172D032EB84EE3B9710E48CAE981ECE4722AA23A104C6D2DE','CARBON_RESULT',5003,'HT-2026-0003','{"task_no":"HT-2026-0003","method":"ISO14067"}',2,'2026-11-05 10:04:00'),
  (7449,449,'2D05076AF706719172D032EB84EE3B9710E48CAE981ECE4722AA23A104C6D2DE','A1E5897A7F4641EE150574AB0FB690BDB4F320BCD9385C1B9E78132F0CEAA7E9','CARBON_REPORT',5304,'BG-2026-0004','{"report_no":"BG-2026-0004","status":"PUBLISHED"}',4,'2026-11-05 10:17:00'),
  (7450,450,'A1E5897A7F4641EE150574AB0FB690BDB4F320BCD9385C1B9E78132F0CEAA7E9','F82A39FEC44D761BE23EE73D893FB3372F8732FC84942D23A524102C14EC0855','PACKAGE',5405,'DB-2026-0005','{"package_no":"DB-2026-0005","encrypt_flag":1}',4,'2026-11-05 10:30:00');

-- 10.16.5 系统监控指标
INSERT INTO `sys_server_metric` (`id`,`metric_type`,`metric_value`,`metric_detail`,`collect_time`) VALUES
  (7501,'CPU',18,'{"host":"qnlct-app-01","cores":8,"load1":0.18}','2026-11-21 00:00:00'),
  (7502,'MEM',49.1,'{"total_gb":64,"used_gb":31.4}','2026-11-21 02:00:00'),
  (7503,'DISK',61,'{"mount":"/data","total_gb":1024,"free_gb":399}','2026-11-21 04:00:00'),
  (7504,'ONLINE_USER',353,'{"gov":24,"agency":18,"enterprise":311}','2026-11-21 06:00:00'),
  (7505,'API_QPS',188.4,'{"peak":301.4,"avg":188.4}','2026-11-21 08:00:00'),
  (7506,'CPU',43,'{"host":"qnlct-app-01","cores":8,"load1":0.43}','2026-11-21 10:00:00'),
  (7507,'MEM',54.2,'{"total_gb":64,"used_gb":34.7}','2026-11-21 12:00:00'),
  (7508,'DISK',56,'{"mount":"/data","total_gb":1024,"free_gb":451}','2026-11-21 14:00:00'),
  (7509,'ONLINE_USER',408,'{"gov":24,"agency":18,"enterprise":366}','2026-11-21 16:00:00'),
  (7510,'API_QPS',273.2,'{"peak":437.1,"avg":273.2}','2026-11-21 18:00:00'),
  (7511,'CPU',28,'{"host":"qnlct-app-01","cores":8,"load1":0.28}','2026-11-21 20:00:00'),
  (7512,'MEM',59.3,'{"total_gb":64,"used_gb":38}','2026-11-21 22:00:00'),
  (7513,'DISK',71,'{"mount":"/data","total_gb":1024,"free_gb":297}','2026-11-22 00:00:00'),
  (7514,'ONLINE_USER',463,'{"gov":24,"agency":18,"enterprise":421}','2026-11-22 02:00:00'),
  (7515,'API_QPS',138,'{"peak":220.8,"avg":138}','2026-11-22 04:00:00'),
  (7516,'CPU',53,'{"host":"qnlct-app-01","cores":8,"load1":0.53}','2026-11-22 06:00:00'),
  (7517,'MEM',64,'{"total_gb":64,"used_gb":41.0}','2026-11-22 08:00:00'),
  (7518,'DISK',66,'{"mount":"/data","total_gb":1024,"free_gb":348}','2026-11-22 10:00:00'),
  (7519,'ONLINE_USER',518,'{"gov":24,"agency":18,"enterprise":476}','2026-11-22 12:00:00'),
  (7520,'API_QPS',223.5,'{"peak":357.6,"avg":223.5}','2026-11-22 14:00:00'),
  (7521,'CPU',38,'{"host":"qnlct-app-01","cores":8,"load1":0.38}','2026-11-22 16:00:00'),
  (7522,'MEM',69.1,'{"total_gb":64,"used_gb":44.2}','2026-11-22 18:00:00'),
  (7523,'DISK',61,'{"mount":"/data","total_gb":1024,"free_gb":399}','2026-11-22 20:00:00'),
  (7524,'ONLINE_USER',573,'{"gov":24,"agency":18,"enterprise":531}','2026-11-22 22:00:00'),
  (7525,'API_QPS',308.3,'{"peak":493.3,"avg":308.3}','2026-11-23 00:00:00'),
  (7526,'CPU',23,'{"host":"qnlct-app-01","cores":8,"load1":0.23}','2026-11-23 02:00:00'),
  (7527,'MEM',44.2,'{"total_gb":64,"used_gb":28.3}','2026-11-23 04:00:00'),
  (7528,'DISK',56,'{"mount":"/data","total_gb":1024,"free_gb":451}','2026-11-23 06:00:00'),
  (7529,'ONLINE_USER',368,'{"gov":24,"agency":18,"enterprise":326}','2026-11-23 08:00:00'),
  (7530,'API_QPS',173.1,'{"peak":277,"avg":173.1}','2026-11-23 10:00:00'),
  (7531,'CPU',48,'{"host":"qnlct-app-01","cores":8,"load1":0.48}','2026-11-23 12:00:00'),
  (7532,'MEM',49.3,'{"total_gb":64,"used_gb":31.6}','2026-11-23 14:00:00'),
  (7533,'DISK',71,'{"mount":"/data","total_gb":1024,"free_gb":297}','2026-11-23 16:00:00'),
  (7534,'ONLINE_USER',423,'{"gov":24,"agency":18,"enterprise":381}','2026-11-23 18:00:00'),
  (7535,'API_QPS',258.6,'{"peak":413.8,"avg":258.6}','2026-11-23 20:00:00'),
  (7536,'CPU',33,'{"host":"qnlct-app-01","cores":8,"load1":0.33}','2026-11-23 22:00:00'),
  (7537,'MEM',54,'{"total_gb":64,"used_gb":34.6}','2026-11-24 00:00:00'),
  (7538,'DISK',66,'{"mount":"/data","total_gb":1024,"free_gb":348}','2026-11-24 02:00:00'),
  (7539,'ONLINE_USER',478,'{"gov":24,"agency":18,"enterprise":436}','2026-11-24 04:00:00'),
  (7540,'API_QPS',123.4,'{"peak":197.4,"avg":123.4}','2026-11-24 06:00:00'),
  (7541,'CPU',18,'{"host":"qnlct-app-01","cores":8,"load1":0.18}','2026-11-24 08:00:00'),
  (7542,'MEM',59.1,'{"total_gb":64,"used_gb":37.8}','2026-11-24 10:00:00'),
  (7543,'DISK',61,'{"mount":"/data","total_gb":1024,"free_gb":399}','2026-11-24 12:00:00'),
  (7544,'ONLINE_USER',533,'{"gov":24,"agency":18,"enterprise":491}','2026-11-24 14:00:00'),
  (7545,'API_QPS',208.2,'{"peak":333.1,"avg":208.2}','2026-11-24 16:00:00'),
  (7546,'CPU',43,'{"host":"qnlct-app-01","cores":8,"load1":0.43}','2026-11-24 18:00:00'),
  (7547,'MEM',64.2,'{"total_gb":64,"used_gb":41.1}','2026-11-24 20:00:00'),
  (7548,'DISK',56,'{"mount":"/data","total_gb":1024,"free_gb":451}','2026-11-24 22:00:00'),
  (7549,'ONLINE_USER',328,'{"gov":24,"agency":18,"enterprise":286}','2026-11-25 00:00:00'),
  (7550,'API_QPS',293,'{"peak":468.8,"avg":293}','2026-11-25 02:00:00'),
  (7551,'CPU',28,'{"host":"qnlct-app-01","cores":8,"load1":0.28}','2026-11-25 04:00:00'),
  (7552,'MEM',69.3,'{"total_gb":64,"used_gb":44.4}','2026-11-25 06:00:00'),
  (7553,'DISK',71,'{"mount":"/data","total_gb":1024,"free_gb":297}','2026-11-25 08:00:00'),
  (7554,'ONLINE_USER',383,'{"gov":24,"agency":18,"enterprise":341}','2026-11-25 10:00:00'),
  (7555,'API_QPS',158.5,'{"peak":253.6,"avg":158.5}','2026-11-25 12:00:00'),
  (7556,'CPU',53,'{"host":"qnlct-app-01","cores":8,"load1":0.53}','2026-11-25 14:00:00'),
  (7557,'MEM',44,'{"total_gb":64,"used_gb":28.2}','2026-11-25 16:00:00'),
  (7558,'DISK',66,'{"mount":"/data","total_gb":1024,"free_gb":348}','2026-11-25 18:00:00'),
  (7559,'ONLINE_USER',438,'{"gov":24,"agency":18,"enterprise":396}','2026-11-25 20:00:00'),
  (7560,'API_QPS',243.3,'{"peak":389.3,"avg":243.3}','2026-11-25 22:00:00');

-- 10.16.6 外部 API 调用日志
INSERT INTO `sys_api_invoke_log` (`id`,`api_type`,`biz_type`,`org_id`,`user_id`,`request_summary`,`success`,`cost_tokens`,`duration_ms`,`error_msg`,`create_time`) VALUES
  (7601,'LLM','AI_CHAT',1001,4,'LLM 调用：碳足迹核算问答',0,NULL,3100,'OCR 图片模糊，无法识别','2026-11-01 08:00:00'),
  (7602,'VISION','LAB_RECOGNIZE',1002,6,'多模态调用：化验单读图识别',1,413,217,NULL,'2026-11-01 08:17:00'),
  (7603,'AMAP','GEOCODE',1003,8,'地址解析：核查点位坐标转换',1,426,254,NULL,'2026-11-01 08:34:00'),
  (7604,'OCR','CHECKIN_ADDR',1004,9,'行政区划坐标检索',1,439,291,NULL,'2026-11-01 08:51:00'),
  (7605,'OSS','FILE_UPLOAD',1005,10,'文件上传：化验单扫描件落盘',1,452,328,NULL,'2026-11-01 09:08:00'),
  (7606,'SMS','NOTIFY',1001,4,'短信发送：待办提醒',1,465,365,NULL,'2026-11-01 09:25:00'),
  (7607,'LLM','AI_CHAT',1002,6,'LLM 调用：碳足迹核算问答',1,478,402,NULL,'2026-11-01 09:42:00'),
  (7608,'VISION','LAB_RECOGNIZE',1003,8,'多模态调用：化验单读图识别',1,491,439,NULL,'2026-11-01 09:59:00'),
  (7609,'AMAP','GEOCODE',1004,9,'地址解析：核查点位坐标转换',1,504,476,NULL,'2026-11-01 10:16:00'),
  (7610,'OCR','CHECKIN_ADDR',1005,10,'行政区划坐标检索',1,517,513,NULL,'2026-11-01 10:33:00'),
  (7611,'OSS','FILE_UPLOAD',1001,4,'文件上传：化验单扫描件落盘',1,530,550,NULL,'2026-11-01 10:50:00'),
  (7612,'SMS','NOTIFY',1002,6,'短信发送：待办提醒',1,543,587,NULL,'2026-11-01 11:07:00'),
  (7613,'LLM','AI_CHAT',1003,8,'LLM 调用：碳足迹核算问答',1,556,624,NULL,'2026-11-01 11:24:00'),
  (7614,'VISION','LAB_RECOGNIZE',1004,9,'多模态调用：化验单读图识别',1,569,661,NULL,'2026-11-01 11:41:00'),
  (7615,'AMAP','GEOCODE',1005,10,'地址解析：核查点位坐标转换',1,582,698,NULL,'2026-11-01 11:58:00'),
  (7616,'OCR','CHECKIN_ADDR',1001,4,'行政区划坐标检索',1,595,735,NULL,'2026-11-01 12:15:00'),
  (7617,'OSS','FILE_UPLOAD',1002,6,'文件上传：化验单扫描件落盘',1,608,772,NULL,'2026-11-01 12:32:00'),
  (7618,'SMS','NOTIFY',1003,8,'短信发送：待办提醒',1,621,809,NULL,'2026-11-01 12:49:00'),
  (7619,'LLM','AI_CHAT',1004,9,'LLM 调用：碳足迹核算问答',1,634,846,NULL,'2026-11-01 13:06:00'),
  (7620,'VISION','LAB_RECOGNIZE',1005,10,'多模态调用：化验单读图识别',0,NULL,3100,'OCR 图片模糊，无法识别','2026-11-01 13:23:00'),
  (7621,'AMAP','GEOCODE',1001,4,'地址解析：核查点位坐标转换',1,660,920,NULL,'2026-11-01 13:40:00'),
  (7622,'OCR','CHECKIN_ADDR',1002,6,'行政区划坐标检索',1,673,957,NULL,'2026-11-01 13:57:00'),
  (7623,'OSS','FILE_UPLOAD',1003,8,'文件上传：化验单扫描件落盘',1,686,994,NULL,'2026-11-01 14:14:00'),
  (7624,'SMS','NOTIFY',1004,9,'短信发送：待办提醒',1,699,1031,NULL,'2026-11-01 14:31:00'),
  (7625,'LLM','AI_CHAT',1005,10,'LLM 调用：碳足迹核算问答',1,712,1068,NULL,'2026-11-01 14:48:00'),
  (7626,'VISION','LAB_RECOGNIZE',1001,4,'多模态调用：化验单读图识别',1,725,1105,NULL,'2026-11-01 15:05:00'),
  (7627,'AMAP','GEOCODE',1002,6,'地址解析：核查点位坐标转换',1,738,1142,NULL,'2026-11-01 15:22:00'),
  (7628,'OCR','CHECKIN_ADDR',1003,8,'行政区划坐标检索',1,751,1179,NULL,'2026-11-01 15:39:00'),
  (7629,'OSS','FILE_UPLOAD',1004,9,'文件上传：化验单扫描件落盘',1,764,1216,NULL,'2026-11-01 15:56:00'),
  (7630,'SMS','NOTIFY',1005,10,'短信发送：待办提醒',1,777,1253,NULL,'2026-11-01 16:13:00'),
  (7631,'LLM','AI_CHAT',1,7,'LLM 调用：碳足迹核算问答',1,790,1290,NULL,'2026-11-01 16:30:00'),
  (7632,'VISION','LAB_RECOGNIZE',1,18,'多模态调用：化验单读图识别',1,803,1327,NULL,'2026-11-01 16:47:00'),
  (7633,'AMAP','GEOCODE',1,2,'地址解析：核查点位坐标转换',1,816,1364,NULL,'2026-11-01 17:04:00'),
  (7634,'OCR','CHECKIN_ADDR',1,5,'行政区划坐标检索',1,829,1401,NULL,'2026-11-01 17:21:00'),
  (7635,'OSS','FILE_UPLOAD',1,7,'文件上传：化验单扫描件落盘',1,842,1438,NULL,'2026-11-01 17:38:00'),
  (7636,'SMS','NOTIFY',1,18,'短信发送：待办提醒',1,855,1475,NULL,'2026-11-01 17:55:00'),
  (7637,'LLM','AI_CHAT',1,2,'LLM 调用：碳足迹核算问答',1,868,1512,NULL,'2026-11-01 18:12:00'),
  (7638,'VISION','LAB_RECOGNIZE',1,5,'多模态调用：化验单读图识别',1,881,1549,NULL,'2026-11-01 18:29:00'),
  (7639,'AMAP','GEOCODE',1,7,'地址解析：核查点位坐标转换',0,NULL,3100,'OCR 图片模糊，无法识别','2026-11-01 18:46:00'),
  (7640,'OCR','CHECKIN_ADDR',1,18,'行政区划坐标检索',1,907,1623,NULL,'2026-11-01 19:03:00'),
  (7641,'OSS','FILE_UPLOAD',1,2,'文件上传：化验单扫描件落盘',1,920,1660,NULL,'2026-11-01 19:20:00'),
  (7642,'SMS','NOTIFY',1,5,'短信发送：待办提醒',1,933,1697,NULL,'2026-11-01 19:37:00'),
  (7643,'LLM','AI_CHAT',1,7,'LLM 调用：碳足迹核算问答',1,946,1734,NULL,'2026-11-01 19:54:00'),
  (7644,'VISION','LAB_RECOGNIZE',1,18,'多模态调用：化验单读图识别',1,959,1771,NULL,'2026-11-01 20:11:00'),
  (7645,'AMAP','GEOCODE',1,2,'地址解析：核查点位坐标转换',1,972,1808,NULL,'2026-11-01 20:28:00'),
  (7646,'OCR','CHECKIN_ADDR',1,5,'行政区划坐标检索',1,985,1845,NULL,'2026-11-01 20:45:00'),
  (7647,'OSS','FILE_UPLOAD',1,7,'文件上传：化验单扫描件落盘',1,998,1882,NULL,'2026-11-01 21:02:00'),
  (7648,'SMS','NOTIFY',1,18,'短信发送：待办提醒',1,1011,1919,NULL,'2026-11-01 21:19:00'),
  (7649,'LLM','AI_CHAT',1,2,'LLM 调用：碳足迹核算问答',1,1024,1956,NULL,'2026-11-01 21:36:00'),
  (7650,'VISION','LAB_RECOGNIZE',1,5,'多模态调用：化验单读图识别',1,1037,1993,NULL,'2026-11-01 21:53:00'),
  (7651,'AMAP','GEOCODE',1,7,'地址解析：核查点位坐标转换',1,1050,2030,NULL,'2026-11-01 22:10:00'),
  (7652,'OCR','CHECKIN_ADDR',1,18,'行政区划坐标检索',1,1063,2067,NULL,'2026-11-01 22:27:00'),
  (7653,'OSS','FILE_UPLOAD',1,2,'文件上传：化验单扫描件落盘',1,1076,2104,NULL,'2026-11-01 22:44:00'),
  (7654,'SMS','NOTIFY',1,5,'短信发送：待办提醒',1,1089,2141,NULL,'2026-11-01 23:01:00'),
  (7655,'LLM','AI_CHAT',1,7,'LLM 调用：碳足迹核算问答',1,1102,2178,NULL,'2026-11-01 23:18:00'),
  (7656,'VISION','LAB_RECOGNIZE',1,18,'多模态调用：化验单读图识别',1,1115,2215,NULL,'2026-11-01 23:35:00'),
  (7657,'AMAP','GEOCODE',1,2,'地址解析：核查点位坐标转换',1,1128,2252,NULL,'2026-11-01 23:52:00'),
  (7658,'OCR','CHECKIN_ADDR',1,5,'行政区划坐标检索',0,NULL,3100,'OCR 图片模糊，无法识别','2026-11-02 00:09:00'),
  (7659,'OSS','FILE_UPLOAD',1,7,'文件上传：化验单扫描件落盘',1,1154,2326,NULL,'2026-11-02 00:26:00'),
  (7660,'SMS','NOTIFY',1,18,'短信发送：待办提醒',1,1167,2363,NULL,'2026-11-02 00:43:00'),
  (7661,'LLM','AI_CHAT',1,2,'LLM 调用：碳足迹核算问答',1,1180,2400,NULL,'2026-11-02 01:00:00'),
  (7662,'VISION','LAB_RECOGNIZE',1,5,'多模态调用：化验单读图识别',1,1193,2437,NULL,'2026-11-02 01:17:00'),
  (7663,'AMAP','GEOCODE',1,7,'地址解析：核查点位坐标转换',1,1206,2474,NULL,'2026-11-02 01:34:00'),
  (7664,'OCR','CHECKIN_ADDR',1,18,'行政区划坐标检索',1,1219,2511,NULL,'2026-11-02 01:51:00'),
  (7665,'OSS','FILE_UPLOAD',1,2,'文件上传：化验单扫描件落盘',1,1232,2548,NULL,'2026-11-02 02:08:00'),
  (7666,'SMS','NOTIFY',1,5,'短信发送：待办提醒',1,1245,2585,NULL,'2026-11-02 02:25:00'),
  (7667,'LLM','AI_CHAT',1,7,'LLM 调用：碳足迹核算问答',1,1258,2622,NULL,'2026-11-02 02:42:00'),
  (7668,'VISION','LAB_RECOGNIZE',1,18,'多模态调用：化验单读图识别',1,1271,2659,NULL,'2026-11-02 02:59:00'),
  (7669,'AMAP','GEOCODE',1,2,'地址解析：核查点位坐标转换',1,1284,2696,NULL,'2026-11-02 03:16:00'),
  (7670,'OCR','CHECKIN_ADDR',1,5,'行政区划坐标检索',1,1297,2733,NULL,'2026-11-02 03:33:00'),
  (7671,'OSS','FILE_UPLOAD',1,7,'文件上传：化验单扫描件落盘',1,1310,2770,NULL,'2026-11-02 03:50:00'),
  (7672,'SMS','NOTIFY',1,18,'短信发送：待办提醒',1,1323,207,NULL,'2026-11-02 04:07:00'),
  (7673,'LLM','AI_CHAT',1,2,'LLM 调用：碳足迹核算问答',1,1336,244,NULL,'2026-11-02 04:24:00'),
  (7674,'VISION','LAB_RECOGNIZE',1,5,'多模态调用：化验单读图识别',1,1349,281,NULL,'2026-11-02 04:41:00'),
  (7675,'AMAP','GEOCODE',1,7,'地址解析：核查点位坐标转换',1,1362,318,NULL,'2026-11-02 04:58:00'),
  (7676,'OCR','CHECKIN_ADDR',1,18,'行政区划坐标检索',1,1375,355,NULL,'2026-11-02 05:15:00'),
  (7677,'OSS','FILE_UPLOAD',1,2,'文件上传：化验单扫描件落盘',0,NULL,3100,'OCR 图片模糊，无法识别','2026-11-02 05:32:00'),
  (7678,'SMS','NOTIFY',1,5,'短信发送：待办提醒',1,1401,429,NULL,'2026-11-02 05:49:00'),
  (7679,'LLM','AI_CHAT',1,7,'LLM 调用：碳足迹核算问答',1,1414,466,NULL,'2026-11-02 06:06:00'),
  (7680,'VISION','LAB_RECOGNIZE',1,18,'多模态调用：化验单读图识别',1,1427,503,NULL,'2026-11-02 06:23:00'),
  (7681,'AMAP','GEOCODE',1,2,'地址解析：核查点位坐标转换',1,1440,540,NULL,'2026-11-02 06:40:00'),
  (7682,'OCR','CHECKIN_ADDR',1,5,'行政区划坐标检索',1,1453,577,NULL,'2026-11-02 06:57:00'),
  (7683,'OSS','FILE_UPLOAD',1,7,'文件上传：化验单扫描件落盘',1,1466,614,NULL,'2026-11-02 07:14:00'),
  (7684,'SMS','NOTIFY',1,18,'短信发送：待办提醒',1,1479,651,NULL,'2026-11-02 07:31:00'),
  (7685,'LLM','AI_CHAT',1,2,'LLM 调用：碳足迹核算问答',1,1492,688,NULL,'2026-11-02 07:48:00'),
  (7686,'VISION','LAB_RECOGNIZE',1,5,'多模态调用：化验单读图识别',1,1505,725,NULL,'2026-11-02 08:05:00'),
  (7687,'AMAP','GEOCODE',1,7,'地址解析：核查点位坐标转换',1,1518,762,NULL,'2026-11-02 08:22:00'),
  (7688,'OCR','CHECKIN_ADDR',1,18,'行政区划坐标检索',1,1531,799,NULL,'2026-11-02 08:39:00'),
  (7689,'OSS','FILE_UPLOAD',1,2,'文件上传：化验单扫描件落盘',1,1544,836,NULL,'2026-11-02 08:56:00'),
  (7690,'SMS','NOTIFY',1,5,'短信发送：待办提醒',1,1557,873,NULL,'2026-11-02 09:13:00'),
  (7691,'LLM','AI_CHAT',1,7,'LLM 调用：碳足迹核算问答',1,1570,910,NULL,'2026-11-02 09:30:00'),
  (7692,'VISION','LAB_RECOGNIZE',1,18,'多模态调用：化验单读图识别',1,1583,947,NULL,'2026-11-02 09:47:00'),
  (7693,'AMAP','GEOCODE',1,2,'地址解析：核查点位坐标转换',1,1596,984,NULL,'2026-11-02 10:04:00'),
  (7694,'OCR','CHECKIN_ADDR',1,5,'行政区划坐标检索',1,1609,1021,NULL,'2026-11-02 10:21:00'),
  (7695,'OSS','FILE_UPLOAD',1,7,'文件上传：化验单扫描件落盘',1,1622,1058,NULL,'2026-11-02 10:38:00'),
  (7696,'SMS','NOTIFY',1,18,'短信发送：待办提醒',0,NULL,3100,'OCR 图片模糊，无法识别','2026-11-02 10:55:00'),
  (7697,'LLM','AI_CHAT',1,2,'LLM 调用：碳足迹核算问答',1,1648,1132,NULL,'2026-11-02 11:12:00'),
  (7698,'VISION','LAB_RECOGNIZE',1,5,'多模态调用：化验单读图识别',1,1661,1169,NULL,'2026-11-02 11:29:00'),
  (7699,'AMAP','GEOCODE',1,7,'地址解析：核查点位坐标转换',1,1674,1206,NULL,'2026-11-02 11:46:00'),
  (7700,'OCR','CHECKIN_ADDR',1,18,'行政区划坐标检索',1,1687,1243,NULL,'2026-11-02 12:03:00');

-- 10.16.7 公开验真访问日志
INSERT INTO `sys_verify_log` (`id`,`passport_id`,`passport_no`,`verify_token`,`result`,`ip`,`user_agent`,`verify_time`) VALUES
  (7801,6001,'QN-PP-2026-0001','QNVT0001X7','FAIL','91.66.8.120','Mozilla/5.0 (Windows NT 10.0) Chrome/120.0','2026-11-18 08:00:00'),
  (7802,6002,'QN-PP-2026-0002','QNVT0002X7','PASS','176.148.21.90','Mozilla/5.0 (iPhone; CPU iPhone OS 17) Safari/17.0','2026-11-18 08:41:00'),
  (7803,6003,'QN-PP-2026-0004','QNVT0004X7','PASS','104.28.32.71','Mozilla/5.0 (Linux; Android 14)','2026-11-18 09:22:00'),
  (7804,6004,'QN-PP-2026-0006','QNVT0006X7','PASS','61.101.87.14','Mozilla/5.0 (Macintosh) Chrome/121.0','2026-11-18 10:03:00'),
  (7805,6005,'QN-PP-2026-0007','QNVT0007X7','PASS','94.200.121.32','python-requests/2.31.0','2026-11-18 10:44:00'),
  (7806,6006,'QN-PP-2026-0008','QNVT0008X7','PASS','1.132.18.210','Mozilla/5.0 (Windows NT 10.0) Chrome/120.0','2026-11-18 11:25:00'),
  (7807,6007,'QN-PP-2026-0009','QNVT0009X7','PASS','113.161.72.14','Mozilla/5.0 (iPhone; CPU iPhone OS 17) Safari/17.0','2026-11-18 12:06:00'),
  (7808,6008,'QN-PP-2026-0010','QNVT0010X7','PASS','91.66.8.120','Mozilla/5.0 (Linux; Android 14)','2026-11-18 12:47:00'),
  (7809,6009,'QN-PP-2026-0011','QNVT0011X7','PASS','176.148.21.90','Mozilla/5.0 (Macintosh) Chrome/121.0','2026-11-18 13:28:00'),
  (7810,6010,'QN-PP-2026-0013','QNVT0013X7','PASS','104.28.32.71','python-requests/2.31.0','2026-11-18 14:09:00'),
  (7811,6011,'QN-PP-2026-0014','QNVT0014X7','PASS','61.101.87.14','Mozilla/5.0 (Windows NT 10.0) Chrome/120.0','2026-11-18 14:50:00'),
  (7812,6012,'QN-PP-2026-0015','QNVT0015X7','PASS','94.200.121.32','Mozilla/5.0 (iPhone; CPU iPhone OS 17) Safari/17.0','2026-11-18 15:31:00'),
  (7813,6013,'QN-PP-2026-0016','QNVT0016X7','PASS','1.132.18.210','Mozilla/5.0 (Linux; Android 14)','2026-11-18 16:12:00'),
  (7814,6014,'QN-PP-2026-0017','QNVT0017X7','PASS','113.161.72.14','Mozilla/5.0 (Macintosh) Chrome/121.0','2026-11-18 16:53:00'),
  (7815,6015,'QN-PP-2026-0018','QNVT0018X7','PASS','91.66.8.120','python-requests/2.31.0','2026-11-18 17:34:00'),
  (7816,6016,'QN-PP-2026-0019','QNVT0019X7','PASS','176.148.21.90','Mozilla/5.0 (Windows NT 10.0) Chrome/120.0','2026-11-18 18:15:00'),
  (7817,6017,'QN-PP-2026-0021','QNVT0021X7','PASS','104.28.32.71','Mozilla/5.0 (iPhone; CPU iPhone OS 17) Safari/17.0','2026-11-18 18:56:00'),
  (7818,6018,'QN-PP-2026-0022','QNVT0022X7','PASS','61.101.87.14','Mozilla/5.0 (Linux; Android 14)','2026-11-18 19:37:00'),
  (7819,6019,'QN-PP-2026-0023','QNVT0023X7','PASS','94.200.121.32','Mozilla/5.0 (Macintosh) Chrome/121.0','2026-11-18 20:18:00'),
  (7820,6020,'QN-PP-2026-0024','QNVT0024X7','PASS','1.132.18.210','python-requests/2.31.0','2026-11-18 20:59:00'),
  (7821,6021,'QN-PP-2026-0026','QNVT0026X7','PASS','113.161.72.14','Mozilla/5.0 (Windows NT 10.0) Chrome/120.0','2026-11-18 21:40:00'),
  (7822,6022,'QN-PP-2026-0027','QNVT0027X7','PASS','91.66.8.120','Mozilla/5.0 (iPhone; CPU iPhone OS 17) Safari/17.0','2026-11-18 22:21:00'),
  (7823,6023,'QN-PP-2026-0028','QNVT0028X7','PASS','176.148.21.90','Mozilla/5.0 (Linux; Android 14)','2026-11-18 23:02:00'),
  (7824,6024,'QN-PP-2026-0029','QNVT0029X7','FAIL','104.28.32.71','Mozilla/5.0 (Macintosh) Chrome/121.0','2026-11-18 23:43:00'),
  (7825,6025,'QN-PP-2026-0030','QNVT0030X7','PASS','61.101.87.14','python-requests/2.31.0','2026-11-19 00:24:00'),
  (7826,6026,'QN-PP-2026-0032','QNVT0032X7','PASS','94.200.121.32','Mozilla/5.0 (Windows NT 10.0) Chrome/120.0','2026-11-19 01:05:00'),
  (7827,6027,'QN-PP-2026-0033','QNVT0033X7','PASS','1.132.18.210','Mozilla/5.0 (iPhone; CPU iPhone OS 17) Safari/17.0','2026-11-19 01:46:00'),
  (7828,6028,'QN-PP-2026-0034','QNVT0034X7','PASS','113.161.72.14','Mozilla/5.0 (Linux; Android 14)','2026-11-19 02:27:00'),
  (7829,6029,'QN-PP-2026-0035','QNVT0035X7','PASS','91.66.8.120','Mozilla/5.0 (Macintosh) Chrome/121.0','2026-11-19 03:08:00'),
  (7830,6030,'QN-PP-2026-0036','QNVT0036X7','PASS','176.148.21.90','python-requests/2.31.0','2026-11-19 03:49:00'),
  (7831,6031,'QN-PP-2026-0038','QNVT0038X7','PASS','104.28.32.71','Mozilla/5.0 (Windows NT 10.0) Chrome/120.0','2026-11-19 04:30:00'),
  (7832,6032,'QN-PP-2026-0039','QNVT0039X7','PASS','61.101.87.14','Mozilla/5.0 (iPhone; CPU iPhone OS 17) Safari/17.0','2026-11-19 05:11:00'),
  (7833,6033,'QN-PP-2026-0040','QNVT0040X7','PASS','94.200.121.32','Mozilla/5.0 (Linux; Android 14)','2026-11-19 05:52:00'),
  (7834,6034,'QN-PP-2026-0041','QNVT0041X7','PASS','1.132.18.210','Mozilla/5.0 (Macintosh) Chrome/121.0','2026-11-19 06:33:00'),
  (7835,6035,'QN-PP-2026-0042','QNVT0042X7','PASS','113.161.72.14','python-requests/2.31.0','2026-11-19 07:14:00'),
  (7836,6036,'QN-PP-2026-0043','QNVT0043X7','PASS','91.66.8.120','Mozilla/5.0 (Windows NT 10.0) Chrome/120.0','2026-11-19 07:55:00'),
  (7837,6037,'QN-PP-2026-0046','QNVT0046X7','PASS','176.148.21.90','Mozilla/5.0 (iPhone; CPU iPhone OS 17) Safari/17.0','2026-11-19 08:36:00'),
  (7838,6038,'QN-PP-2026-0047','QNVT0047X7','PASS','104.28.32.71','Mozilla/5.0 (Linux; Android 14)','2026-11-19 09:17:00'),
  (7839,6039,'QN-PP-2026-0048','QNVT0048X7','PASS','61.101.87.14','Mozilla/5.0 (Macintosh) Chrome/121.0','2026-11-19 09:58:00'),
  (7840,6040,'QN-PP-2026-0049','QNVT0049X7','PASS','94.200.121.32','python-requests/2.31.0','2026-11-19 10:39:00'),
  (7841,6041,'QN-PP-2026-0051','QNVT0051X7','PASS','1.132.18.210','Mozilla/5.0 (Windows NT 10.0) Chrome/120.0','2026-11-19 11:20:00'),
  (7842,6042,'QN-PP-2026-0052','QNVT0052X7','PASS','113.161.72.14','Mozilla/5.0 (iPhone; CPU iPhone OS 17) Safari/17.0','2026-11-19 12:01:00'),
  (7843,6043,'QN-PP-2026-0053','QNVT0053X7','PASS','91.66.8.120','Mozilla/5.0 (Linux; Android 14)','2026-11-19 12:42:00'),
  (7844,6044,'QN-PP-2026-0054','QNVT0054X7','PASS','176.148.21.90','Mozilla/5.0 (Macintosh) Chrome/121.0','2026-11-19 13:23:00'),
  (7845,6045,'QN-PP-2026-0055','QNVT0055X7','PASS','104.28.32.71','python-requests/2.31.0','2026-11-19 14:04:00'),
  (7846,6046,'QN-PP-2026-0057','QNVT0057X7','PASS','61.101.87.14','Mozilla/5.0 (Windows NT 10.0) Chrome/120.0','2026-11-19 14:45:00'),
  (7847,6047,'QN-PP-2026-0058','QNVT0058X7','FAIL','94.200.121.32','Mozilla/5.0 (iPhone; CPU iPhone OS 17) Safari/17.0','2026-11-19 15:26:00'),
  (7848,6048,'QN-PP-2026-0059','QNVT0059X7','PASS','1.132.18.210','Mozilla/5.0 (Linux; Android 14)','2026-11-19 16:07:00'),
  (7849,6001,'QN-PP-2026-0001','QNVT0001X7','PASS','113.161.72.14','Mozilla/5.0 (Macintosh) Chrome/121.0','2026-11-19 16:48:00'),
  (7850,6002,'QN-PP-2026-0002','QNVT0002X7','PASS','91.66.8.120','python-requests/2.31.0','2026-11-19 17:29:00'),
  (7851,6003,'QN-PP-2026-0004','QNVT0004X7','PASS','176.148.21.90','Mozilla/5.0 (Windows NT 10.0) Chrome/120.0','2026-11-19 18:10:00'),
  (7852,6004,'QN-PP-2026-0006','QNVT0006X7','PASS','104.28.32.71','Mozilla/5.0 (iPhone; CPU iPhone OS 17) Safari/17.0','2026-11-19 18:51:00'),
  (7853,6005,'QN-PP-2026-0007','QNVT0007X7','PASS','61.101.87.14','Mozilla/5.0 (Linux; Android 14)','2026-11-19 19:32:00'),
  (7854,6006,'QN-PP-2026-0008','QNVT0008X7','PASS','94.200.121.32','Mozilla/5.0 (Macintosh) Chrome/121.0','2026-11-19 20:13:00'),
  (7855,6007,'QN-PP-2026-0009','QNVT0009X7','PASS','1.132.18.210','python-requests/2.31.0','2026-11-19 20:54:00'),
  (7856,6008,'QN-PP-2026-0010','QNVT0010X7','PASS','113.161.72.14','Mozilla/5.0 (Windows NT 10.0) Chrome/120.0','2026-11-19 21:35:00'),
  (7857,6009,'QN-PP-2026-0011','QNVT0011X7','PASS','91.66.8.120','Mozilla/5.0 (iPhone; CPU iPhone OS 17) Safari/17.0','2026-11-19 22:16:00'),
  (7858,6010,'QN-PP-2026-0013','QNVT0013X7','PASS','176.148.21.90','Mozilla/5.0 (Linux; Android 14)','2026-11-19 22:57:00'),
  (7859,6011,'QN-PP-2026-0014','QNVT0014X7','PASS','104.28.32.71','Mozilla/5.0 (Macintosh) Chrome/121.0','2026-11-19 23:38:00'),
  (7860,6012,'QN-PP-2026-0015','QNVT0015X7','PASS','61.101.87.14','python-requests/2.31.0','2026-11-20 00:19:00');

-- 10.16.8 AI 对话会话与消息
INSERT INTO `ai_conversation` (`id`,`user_id`,`org_id`,`session_id`,`title`,`model`,`status`,`create_time`,`update_time`) VALUES
  (7901,4,1001,'sess-20261127-001','精煤出口德国碳足迹核算咨询','qwen-plus','ACTIVE','2026-11-01 09:30:00','2026-11-01 10:15:00'),
  (7902,6,1002,'sess-20261127-002','磷酸铁锂正极材料欧盟电池法案边界','qwen-turbo','ACTIVE','2026-11-02 10:30:00','2026-11-02 11:15:00'),
  (7903,8,1003,'sess-20261127-003','磷酸二铵 CBAM 过渡期填报口径','qwen-max','ACTIVE','2026-11-03 11:30:00','2026-11-03 12:15:00'),
  (7904,9,1004,'sess-20261127-004','原铝锭 PFC 阳极效应排放测算','qwen-plus','ACTIVE','2026-11-04 12:30:00','2026-11-04 13:15:00'),
  (7905,13,1008,'sess-20261127-005','灰氢碳强度与欧盟配额对比','qwen-turbo','ACTIVE','2026-11-05 13:30:00','2026-11-05 14:15:00'),
  (7906,14,1010,'sess-20261127-006','NCM811 前驱体出口美国合规要点','qwen-max','ACTIVE','2026-11-06 14:30:00','2026-11-06 15:15:00'),
  (7907,4,1001,'sess-20261127-007','精煤出口德国碳足迹核算咨询','qwen-plus','ACTIVE','2026-11-07 15:30:00','2026-11-07 16:15:00'),
  (7908,6,1002,'sess-20261127-008','磷酸铁锂正极材料欧盟电池法案边界','qwen-turbo','ACTIVE','2026-11-08 16:30:00','2026-11-08 17:15:00'),
  (7909,8,1003,'sess-20261127-009','磷酸二铵 CBAM 过渡期填报口径','qwen-max','ACTIVE','2026-11-09 09:30:00','2026-11-09 10:15:00'),
  (7910,9,1004,'sess-20261127-010','原铝锭 PFC 阳极效应排放测算','qwen-plus','ACTIVE','2026-11-10 10:30:00','2026-11-10 11:15:00'),
  (7911,13,1008,'sess-20261127-011','灰氢碳强度与欧盟配额对比','qwen-turbo','ACTIVE','2026-11-11 11:30:00','2026-11-11 12:15:00'),
  (7912,14,1010,'sess-20261127-012','NCM811 前驱体出口美国合规要点','qwen-max','ACTIVE','2026-11-12 12:30:00','2026-11-12 13:15:00'),
  (7913,4,1001,'sess-20261127-013','精煤出口德国碳足迹核算咨询','qwen-plus','ACTIVE','2026-11-13 13:30:00','2026-11-13 14:15:00'),
  (7914,6,1002,'sess-20261127-014','磷酸铁锂正极材料欧盟电池法案边界','qwen-turbo','ACTIVE','2026-11-14 14:30:00','2026-11-14 15:15:00'),
  (7915,8,1003,'sess-20261127-015','磷酸二铵 CBAM 过渡期填报口径','qwen-max','CLOSED','2026-11-15 15:30:00','2026-11-15 16:15:00'),
  (7916,9,1004,'sess-20261127-016','原铝锭 PFC 阳极效应排放测算','qwen-plus','CLOSED','2026-11-16 16:30:00','2026-11-16 17:15:00'),
  (7917,13,1008,'sess-20261127-017','灰氢碳强度与欧盟配额对比','qwen-turbo','CLOSED','2026-11-17 09:30:00','2026-11-17 10:15:00'),
  (7918,14,1010,'sess-20261127-018','NCM811 前驱体出口美国合规要点','qwen-max','CLOSED','2026-11-18 10:30:00','2026-11-18 11:15:00'),
  (7919,4,1001,'sess-20261127-019','精煤出口德国碳足迹核算咨询','qwen-plus','CLOSED','2026-11-01 11:30:00','2026-11-01 12:15:00'),
  (7920,6,1002,'sess-20261127-020','磷酸铁锂正极材料欧盟电池法案边界','qwen-turbo','CLOSED','2026-11-02 12:30:00','2026-11-02 13:15:00');
INSERT INTO `ai_message` (`id`,`conversation_id`,`role`,`content`,`model`,`prompt_tokens`,`completion_tokens`,`latency_ms`,`error_msg`,`create_time`) VALUES
  (8001,7901,'USER','请帮我核算精煤出口德国的碳足迹，边界怎么取？','qwen-plus',180,0,0,NULL,'2026-11-20 10:00:00'),
  (8002,7901,'ASSISTANT','建议包含上游锂盐与磷铁前驱体、电力、天然气的范围一二排放，并补充运输与包装的范围三排放。','qwen-plus',0,307,619,NULL,'2026-11-20 10:04:00'),
  (8003,7901,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,314,638,NULL,'2026-11-20 10:08:00'),
  (8004,7902,'USER','原铝锭的 PFC 阳极效应排放怎么测？','qwen-plus',189,0,0,NULL,'2026-11-20 10:12:00'),
  (8005,7902,'ASSISTANT','建议按煤气化制氢的原料煤、氧气、电耗与蒸汽分摊口径核算，对外输出热值并入系统边界。','qwen-plus',0,328,676,NULL,'2026-11-20 10:16:00'),
  (8006,7902,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,335,695,NULL,'2026-11-20 10:20:00'),
  (8007,7903,'USER','请帮我核算精煤出口德国的碳足迹，边界怎么取？','qwen-plus',198,0,0,NULL,'2026-11-20 10:24:00'),
  (8008,7903,'ASSISTANT','建议包含上游锂盐与磷铁前驱体、电力、天然气的范围一二排放，并补充运输与包装的范围三排放。','qwen-plus',0,349,733,NULL,'2026-11-20 10:28:00'),
  (8009,7903,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,356,752,NULL,'2026-11-20 10:32:00'),
  (8010,7904,'USER','原铝锭的 PFC 阳极效应排放怎么测？','qwen-plus',207,0,0,NULL,'2026-11-20 10:36:00'),
  (8011,7904,'ASSISTANT','建议按煤气化制氢的原料煤、氧气、电耗与蒸汽分摊口径核算，对外输出热值并入系统边界。','qwen-plus',0,370,790,NULL,'2026-11-20 10:40:00'),
  (8012,7904,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,377,809,NULL,'2026-11-20 10:44:00'),
  (8013,7905,'USER','请帮我核算精煤出口德国的碳足迹，边界怎么取？','qwen-plus',216,0,0,NULL,'2026-11-20 10:48:00'),
  (8014,7905,'ASSISTANT','建议包含上游锂盐与磷铁前驱体、电力、天然气的范围一二排放，并补充运输与包装的范围三排放。','qwen-plus',0,391,847,NULL,'2026-11-20 10:52:00'),
  (8015,7905,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,398,866,NULL,'2026-11-20 10:56:00'),
  (8016,7906,'USER','原铝锭的 PFC 阳极效应排放怎么测？','qwen-plus',225,0,0,NULL,'2026-11-20 11:00:00'),
  (8017,7906,'ASSISTANT','建议按煤气化制氢的原料煤、氧气、电耗与蒸汽分摊口径核算，对外输出热值并入系统边界。','qwen-plus',0,412,904,NULL,'2026-11-20 11:04:00'),
  (8018,7906,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,419,923,NULL,'2026-11-20 11:08:00'),
  (8019,7907,'USER','请帮我核算精煤出口德国的碳足迹，边界怎么取？','qwen-plus',234,0,0,NULL,'2026-11-20 11:12:00'),
  (8020,7907,'ASSISTANT','建议包含上游锂盐与磷铁前驱体、电力、天然气的范围一二排放，并补充运输与包装的范围三排放。','qwen-plus',0,433,961,NULL,'2026-11-20 11:16:00'),
  (8021,7907,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,440,980,NULL,'2026-11-20 11:20:00'),
  (8022,7908,'USER','磷酸铁锂正极材料出口欧盟需要包含哪些供应链排放？','qwen-plus',243,0,0,NULL,'2026-11-20 11:24:00'),
  (8023,7908,'ASSISTANT','建议优先采用实测活动数据；缺失时按欧盟公布的国家默认值并保留来源说明，避免重复扣减免费配额。','qwen-plus',0,454,1018,NULL,'2026-11-20 11:28:00'),
  (8024,7908,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,461,1037,NULL,'2026-11-20 11:32:00'),
  (8025,7909,'USER','灰氢出口新加坡的碳强度怎么计算？','qwen-plus',252,0,0,NULL,'2026-11-20 11:36:00'),
  (8026,7909,'ASSISTANT','建议同步核对电池法案碳足迹声明与 TSCA 报告口径，补充镍钴产地证明与回收料占比声明。','qwen-plus',0,475,1075,NULL,'2026-11-20 11:40:00'),
  (8027,7909,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,482,1094,NULL,'2026-11-20 11:44:00'),
  (8028,7910,'USER','磷酸铁锂正极材料出口欧盟需要包含哪些供应链排放？','qwen-plus',261,0,0,NULL,'2026-11-20 11:48:00'),
  (8029,7910,'ASSISTANT','建议优先采用实测活动数据；缺失时按欧盟公布的国家默认值并保留来源说明，避免重复扣减免费配额。','qwen-plus',0,496,1132,NULL,'2026-11-20 11:52:00'),
  (8030,7910,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,503,1151,NULL,'2026-11-20 11:56:00'),
  (8031,7911,'USER','灰氢出口新加坡的碳强度怎么计算？','qwen-plus',270,0,0,NULL,'2026-11-20 12:00:00'),
  (8032,7911,'ASSISTANT','建议同步核对电池法案碳足迹声明与 TSCA 报告口径，补充镍钴产地证明与回收料占比声明。','qwen-plus',0,517,1189,NULL,'2026-11-20 12:04:00'),
  (8033,7911,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,524,1208,NULL,'2026-11-20 12:08:00'),
  (8034,7912,'USER','磷酸铁锂正极材料出口欧盟需要包含哪些供应链排放？','qwen-plus',279,0,0,NULL,'2026-11-20 12:12:00'),
  (8035,7912,'ASSISTANT','建议优先采用实测活动数据；缺失时按欧盟公布的国家默认值并保留来源说明，避免重复扣减免费配额。','qwen-plus',0,538,1246,NULL,'2026-11-20 12:16:00'),
  (8036,7912,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,545,1265,NULL,'2026-11-20 12:20:00'),
  (8037,7913,'USER','灰氢出口新加坡的碳强度怎么计算？','qwen-plus',288,0,0,NULL,'2026-11-20 12:24:00'),
  (8038,7913,'ASSISTANT','建议同步核对电池法案碳足迹声明与 TSCA 报告口径，补充镍钴产地证明与回收料占比声明。','qwen-plus',0,559,1303,NULL,'2026-11-20 12:28:00'),
  (8039,7913,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,566,1322,NULL,'2026-11-20 12:32:00'),
  (8040,7914,'USER','磷酸铁锂正极材料出口欧盟需要包含哪些供应链排放？','qwen-plus',297,0,0,NULL,'2026-11-20 12:36:00'),
  (8041,7914,'ASSISTANT','建议采用 ISO14067 摇篮到大门边界：开采、洗选、铁路短驳与水运至德国口岸均需计入，热值作为分配依据。','qwen-plus',0,580,1360,NULL,'2026-11-20 12:40:00'),
  (8042,7914,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,587,1379,NULL,'2026-11-20 12:44:00'),
  (8043,7915,'USER','磷酸二铵 CBAM 申报的默认值怎么用？','qwen-plus',306,0,0,NULL,'2026-11-20 12:48:00'),
  (8044,7915,'ASSISTANT','建议按企业实测阳极效应频率与时长年化测算，缺失时采用国际铝协默认系数并做本地化修正。','qwen-plus',0,601,1417,NULL,'2026-11-20 12:52:00'),
  (8045,7915,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,608,1436,NULL,'2026-11-20 12:56:00'),
  (8046,7916,'USER','三元前驱体出口美国需要注意哪些合规口径？','qwen-plus',315,0,0,NULL,'2026-11-20 13:00:00'),
  (8047,7916,'ASSISTANT','建议采用 ISO14067 摇篮到大门边界：开采、洗选、铁路短驳与水运至德国口岸均需计入，热值作为分配依据。','qwen-plus',0,622,1474,NULL,'2026-11-20 13:04:00'),
  (8048,7916,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,629,1493,NULL,'2026-11-20 13:08:00'),
  (8049,7917,'USER','磷酸二铵 CBAM 申报的默认值怎么用？','qwen-plus',324,0,0,NULL,'2026-11-20 13:12:00'),
  (8050,7917,'ASSISTANT','建议按企业实测阳极效应频率与时长年化测算，缺失时采用国际铝协默认系数并做本地化修正。','qwen-plus',0,643,1531,NULL,'2026-11-20 13:16:00'),
  (8051,7917,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,650,1550,NULL,'2026-11-20 13:20:00'),
  (8052,7918,'USER','三元前驱体出口美国需要注意哪些合规口径？','qwen-plus',333,0,0,NULL,'2026-11-20 13:24:00'),
  (8053,7918,'ASSISTANT','建议采用 ISO14067 摇篮到大门边界：开采、洗选、铁路短驳与水运至德国口岸均需计入，热值作为分配依据。','qwen-plus',0,664,1588,NULL,'2026-11-20 13:28:00'),
  (8054,7918,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,671,1607,NULL,'2026-11-20 13:32:00'),
  (8055,7919,'USER','磷酸二铵 CBAM 申报的默认值怎么用？','qwen-plus',342,0,0,NULL,'2026-11-20 13:36:00'),
  (8056,7919,'ASSISTANT','建议按企业实测阳极效应频率与时长年化测算，缺失时采用国际铝协默认系数并做本地化修正。','qwen-plus',0,685,1645,NULL,'2026-11-20 13:40:00'),
  (8057,7919,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,692,1664,NULL,'2026-11-20 13:44:00'),
  (8058,7920,'USER','三元前驱体出口美国需要注意哪些合规口径？','qwen-plus',351,0,0,NULL,'2026-11-20 13:48:00'),
  (8059,7920,'ASSISTANT','建议采用 ISO14067 摇篮到大门边界：开采、洗选、铁路短驳与水运至德国口岸均需计入，热值作为分配依据。','qwen-plus',0,706,1702,NULL,'2026-11-20 13:52:00'),
  (8060,7920,'SYSTEM','系统提示：以上内容为演示数据，正式核算请以备案核查机构确认口径为准。','qwen-plus',0,713,1721,NULL,'2026-11-20 13:56:00');

-- 10.16.9 OCR 识别任务
INSERT INTO `ocr_task` (`id`,`org_id`,`file_id`,`biz_type`,`biz_id`,`engine`,`doc_type`,`status`,`result_json`,`error_msg`,`duration_ms`,`create_time`,`finish_time`) VALUES
  (8101,1001,7001,'LAB_REPORT',4001,'PADDLE','表格','FAILED',NULL,'图片倾斜过大，无法矫正',5200,'2026-10-20 09:00:00','2026-10-20 09:01:00'),
  (8102,1001,7002,'LAB_REPORT',4002,'ALIYUN','表格','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1131,'2026-10-20 09:13:00','2026-10-20 09:14:00'),
  (8103,1002,7003,'LAB_REPORT',4003,'PADDLE','表格','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1162,'2026-10-20 09:26:00','2026-10-20 09:27:00'),
  (8104,1002,7004,'LAB_REPORT',4004,'ALIYUN','全文','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1193,'2026-10-20 09:39:00','2026-10-20 09:40:00'),
  (8105,1002,7005,'LAB_REPORT',4005,'PADDLE','全文','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1224,'2026-10-20 09:52:00','2026-10-20 09:53:00'),
  (8106,1003,7006,'LAB_REPORT',4006,'ALIYUN','表格','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1255,'2026-10-20 10:05:00','2026-10-20 10:06:00'),
  (8107,1003,7007,'LAB_REPORT',4007,'PADDLE','表格','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1286,'2026-10-20 10:18:00','2026-10-20 10:19:00'),
  (8108,1004,7008,'LAB_REPORT',4008,'ALIYUN','表格','QUEUED',NULL,NULL,NULL,'2026-10-20 10:31:00',NULL),
  (8109,1004,7009,'LAB_REPORT',4009,'PADDLE','全文','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1348,'2026-10-20 10:44:00','2026-10-20 10:45:00'),
  (8110,1005,7010,'LAB_REPORT',4010,'ALIYUN','全文','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1379,'2026-10-20 10:57:00','2026-10-20 10:58:00'),
  (8111,1006,7011,'LAB_REPORT',4011,'PADDLE','表格','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1410,'2026-10-20 11:10:00','2026-10-20 11:11:00'),
  (8112,1008,7012,'LAB_REPORT',4012,'ALIYUN','表格','RUNNING',NULL,NULL,NULL,'2026-10-20 11:23:00',NULL),
  (8113,1010,7013,'LAB_REPORT',4013,'PADDLE','表格','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1472,'2026-10-20 11:36:00','2026-10-20 11:37:00'),
  (8114,1010,7014,'LAB_REPORT',4014,'ALIYUN','全文','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1503,'2026-10-20 11:49:00','2026-10-20 11:50:00'),
  (8115,1011,7015,'LAB_REPORT',4015,'PADDLE','全文','QUEUED',NULL,NULL,NULL,'2026-10-20 12:02:00',NULL),
  (8116,1013,7016,'LAB_REPORT',4016,'ALIYUN','表格','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1565,'2026-10-20 12:15:00','2026-10-20 12:16:00'),
  (8117,1014,7017,'LAB_REPORT',4017,'PADDLE','表格','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1596,'2026-10-20 12:28:00','2026-10-20 12:29:00'),
  (8118,1001,7018,'LAB_REPORT',4018,'ALIYUN','表格','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1627,'2026-10-20 12:41:00','2026-10-20 12:42:00'),
  (8119,1002,7019,'LAB_REPORT',4019,'PADDLE','全文','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1658,'2026-10-20 12:54:00','2026-10-20 12:55:00'),
  (8120,1004,7020,'LAB_REPORT',4020,'ALIYUN','全文','FAILED',NULL,'图片倾斜过大，无法矫正',5200,'2026-10-20 13:07:00','2026-10-20 13:08:00'),
  (8121,1005,7021,'LAB_REPORT',4021,'PADDLE','表格','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1720,'2026-10-20 13:20:00','2026-10-20 13:21:00'),
  (8122,1006,7022,'LAB_REPORT',4022,'ALIYUN','表格','QUEUED',NULL,NULL,NULL,'2026-10-20 13:33:00',NULL),
  (8123,1008,7023,'LAB_REPORT',4023,'PADDLE','表格','RUNNING',NULL,NULL,NULL,'2026-10-20 13:46:00',NULL),
  (8124,1001,7024,'LAB_REPORT',4024,'ALIYUN','全文','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1813,'2026-10-20 13:59:00','2026-10-20 14:00:00'),
  (8125,1002,7025,'LAB_REPORT',4025,'PADDLE','全文','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1844,'2026-10-20 14:12:00','2026-10-20 14:13:00'),
  (8126,1001,7001,'LAB_REPORT',4001,'ALIYUN','表格','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1875,'2026-10-20 14:25:00','2026-10-20 14:26:00'),
  (8127,1001,7002,'LAB_REPORT',4002,'PADDLE','表格','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1906,'2026-10-20 14:38:00','2026-10-20 14:39:00'),
  (8128,1002,7003,'LAB_REPORT',4003,'ALIYUN','表格','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1937,'2026-10-20 14:51:00','2026-10-20 14:52:00'),
  (8129,1002,7004,'LAB_REPORT',4004,'PADDLE','全文','QUEUED',NULL,NULL,NULL,'2026-10-20 15:04:00',NULL),
  (8130,1002,7005,'LAB_REPORT',4005,'ALIYUN','全文','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,1999,'2026-10-20 15:17:00','2026-10-20 15:18:00'),
  (8131,1003,7006,'LAB_REPORT',4006,'PADDLE','表格','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,2030,'2026-10-20 15:30:00','2026-10-20 15:31:00'),
  (8132,1003,7007,'LAB_REPORT',4007,'ALIYUN','表格','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,2061,'2026-10-20 15:43:00','2026-10-20 15:44:00'),
  (8133,1004,7008,'LAB_REPORT',4008,'PADDLE','表格','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,2092,'2026-10-20 15:56:00','2026-10-20 15:57:00'),
  (8134,1004,7009,'LAB_REPORT',4009,'ALIYUN','全文','RUNNING',NULL,NULL,NULL,'2026-10-20 16:09:00',NULL),
  (8135,1005,7010,'LAB_REPORT',4010,'PADDLE','全文','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,2154,'2026-10-20 16:22:00','2026-10-20 16:23:00'),
  (8136,1006,7011,'LAB_REPORT',4011,'ALIYUN','表格','QUEUED',NULL,NULL,NULL,'2026-10-20 16:35:00',NULL),
  (8137,1008,7012,'LAB_REPORT',4012,'PADDLE','表格','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,2216,'2026-10-20 16:48:00','2026-10-20 16:49:00'),
  (8138,1010,7013,'LAB_REPORT',4013,'ALIYUN','表格','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,2247,'2026-10-20 17:01:00','2026-10-20 17:02:00'),
  (8139,1010,7014,'LAB_REPORT',4014,'PADDLE','全文','FAILED',NULL,'图片倾斜过大，无法矫正',5200,'2026-10-20 17:14:00','2026-10-20 17:15:00'),
  (8140,1011,7015,'LAB_REPORT',4015,'ALIYUN','全文','SUCCESS','{"confidence":0.97,"fields":"demo"}',NULL,2309,'2026-10-20 17:27:00','2026-10-20 17:28:00');


-- ============ 国际物流真实航路（海运经马六甲/苏伊士等） ============
-- ============================================================================
-- 黔能碳溯 · 国际物流真实航路修正（2026-11-29）
-- 问题：跨国运单只有起终点两点，地图呈“直线运”，不符合真实海运航线。
-- 处理：为国际海运补齐真实航路节点，并修正里程（按航路约算）。
-- 幂等：可重复执行。
-- ============================================================================

-- ---------- 欧洲线（汉堡）：马六甲 → 印度洋 → 亚丁湾 → 苏伊士 → 地中海 → 直布罗陀 → 大西洋 ----------
UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '马六甲海峡', 'lng', 103.80, 'lat', 1.35),
      JSON_OBJECT('name', '印度洋', 'lng', 78.00, 'lat', 6.00),
      JSON_OBJECT('name', '亚丁湾', 'lng', 49.00, 'lat', 12.20),
      JSON_OBJECT('name', '苏伊士运河', 'lng', 32.55, 'lat', 29.93),
      JSON_OBJECT('name', '地中海', 'lng', 18.00, 'lat', 36.00),
      JSON_OBJECT('name', '直布罗陀海峡', 'lng', -5.60, 'lat', 36.00),
      JSON_OBJECT('name', '大西洋', 'lng', -9.00, 'lat', 44.00),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    ),
    mileage_km = CASE
      WHEN start_name LIKE '%上海%' THEN 15800
      WHEN start_name LIKE '%深圳%' THEN 16500
      ELSE 17000 END
WHERE deleted = 0 AND end_name LIKE '%汉堡港%';

-- ---------- 鹿特丹 / 安特卫普：苏伊士 → 直布罗陀 → 英吉利海峡 ----------
UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '马六甲海峡', 'lng', 103.80, 'lat', 1.35),
      JSON_OBJECT('name', '印度洋', 'lng', 78.00, 'lat', 6.00),
      JSON_OBJECT('name', '亚丁湾', 'lng', 49.00, 'lat', 12.20),
      JSON_OBJECT('name', '苏伊士运河', 'lng', 32.55, 'lat', 29.93),
      JSON_OBJECT('name', '地中海', 'lng', 18.00, 'lat', 36.00),
      JSON_OBJECT('name', '直布罗陀海峡', 'lng', -5.60, 'lat', 36.00),
      JSON_OBJECT('name', '英吉利海峡', 'lng', -1.50, 'lat', 49.50),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    ),
    mileage_km = CASE
      WHEN start_name LIKE '%上海%' THEN 15600
      WHEN start_name LIKE '%深圳%' THEN 16300
      ELSE 16800 END
WHERE deleted = 0 AND (end_name LIKE '%鹿特丹港%' OR end_name LIKE '%安特卫普%');

-- ---------- 热那亚：苏伊士 → 地中海 ----------
UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '马六甲海峡', 'lng', 103.80, 'lat', 1.35),
      JSON_OBJECT('name', '印度洋', 'lng', 78.00, 'lat', 6.00),
      JSON_OBJECT('name', '亚丁湾', 'lng', 49.00, 'lat', 12.20),
      JSON_OBJECT('name', '苏伊士运河', 'lng', 32.55, 'lat', 29.93),
      JSON_OBJECT('name', '地中海', 'lng', 18.00, 'lat', 36.00),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    ),
    mileage_km = 14500
WHERE deleted = 0 AND end_name LIKE '%热那亚港%';

-- ---------- 中东线（杰贝阿里）：马六甲 → 印度洋 → 霍尔木兹 ----------
UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '马六甲海峡', 'lng', 103.80, 'lat', 1.35),
      JSON_OBJECT('name', '印度洋', 'lng', 72.00, 'lat', 10.00),
      JSON_OBJECT('name', '霍尔木兹海峡', 'lng', 56.50, 'lat', 26.50),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    ),
    mileage_km = CASE WHEN start_name LIKE '%深圳%' THEN 9800 ELSE 9500 END
WHERE deleted = 0 AND end_name LIKE '%杰贝阿里港%';

-- ---------- 美洲线（洛杉矶/长滩）：巴士海峡 → 北太平洋 ----------
UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '巴士海峡', 'lng', 121.50, 'lat', 20.50),
      JSON_OBJECT('name', '北太平洋', 'lng', 170.00, 'lat', 35.00),
      JSON_OBJECT('name', '东太平洋', 'lng', -150.00, 'lat', 42.00),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    ),
    mileage_km = CASE WHEN end_name LIKE '%长滩%' THEN 11500 ELSE 11600 END
WHERE deleted = 0 AND (end_name LIKE '%洛杉矶港%' OR end_name LIKE '%长滩港%');

-- ---------- 澳洲线（墨尔本）：望加锡 → 帝汶海 → 澳西 ----------
UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '望加锡海峡', 'lng', 117.00, 'lat', -2.00),
      JSON_OBJECT('name', '帝汶海', 'lng', 126.00, 'lat', -11.00),
      JSON_OBJECT('name', '澳大利亚西海岸', 'lng', 114.00, 'lat', -30.00),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    ),
    mileage_km = 9100
WHERE deleted = 0 AND end_name LIKE '%墨尔本港%';

-- ---------- 东北亚线（釜山）：东海沿岸 ----------
UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '东海', 'lng', 124.00, 'lat', 30.00),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    ),
    mileage_km = CASE WHEN start_name LIKE '%深圳%' THEN 2400 ELSE 2300 END
WHERE deleted = 0 AND end_name LIKE '%釜山港%';

-- ---------- 东南亚线（新加坡）：南海 ----------
UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '南海', 'lng', 110.00, 'lat', 10.00),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    ),
    mileage_km = 2600
WHERE deleted = 0 AND end_name LIKE '%新加坡裕廊港%';

-- ---------- 国内铁路/公路长途：补中途枢纽 ----------
UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '南宁', 'lng', 108.32, 'lat', 22.82),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    )
WHERE deleted = 0 AND end_name LIKE '%防城港%' AND start_name NOT LIKE '%防城港%'
  AND JSON_LENGTH(route_json) <= 2;

UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '广州', 'lng', 113.26, 'lat', 23.13),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    )
WHERE deleted = 0 AND (end_name LIKE '%深圳盐田港%' OR end_name LIKE '%深圳蛇口港%')
  AND start_name NOT LIKE '%深圳%' AND JSON_LENGTH(route_json) <= 2;

UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '长沙', 'lng', 112.94, 'lat', 28.23),
      JSON_OBJECT('name', '南昌', 'lng', 115.86, 'lat', 28.68),
      JSON_OBJECT('name', '杭州', 'lng', 120.16, 'lat', 30.27),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    )
WHERE deleted = 0 AND end_name LIKE '%上海洋山港%' AND JSON_LENGTH(route_json) <= 2;

SELECT 'sea routes applied' AS result;

-- ============================================================================
-- Phase 2/3 新表（2026-11-29 合并进全量初始化，保证全新库一次建齐 58 表）
-- ============================================================================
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
-- 演示账号密码占位符 → 真实 BCrypt 哈希（口令保持各端演示口令）
-- superadmin/admin888 · gov*/gov888 · agency/agency888 · enterprise*/ent888 · national/nat888
UPDATE `sys_user` SET `password`='$2a$10$HrZ9Y5c4EFts9yHaUO7S6e6OLEk/IX62IkAFph/hGtYSYtZOWGqe.' WHERE `username`='superadmin';
UPDATE `sys_user` SET `password`='$2a$10$TmoA5jFNej.lmurPdpawDOvWrENB0ouvHox9sjWblrkNEzgYbbal.' WHERE `username`='national';
UPDATE `sys_user` SET `password`='$2a$10$za79rLBsO11sucFZd.kwS.IyRpbepf9cQcly.WZIRhNjdfrfdPBmq' WHERE `user_type`='GOV' AND `username`<>'national';
UPDATE `sys_user` SET `password`='$2a$10$yA2cuMy8L7jYzv2GUC2uSOQlElUiMdxGSDFeO4GboiR0ugJHCHGWm' WHERE `user_type`='AGENCY';
UPDATE `sys_user` SET `password`='$2a$10$hT.60lWFF1xaGBshpSiQFOSRkrrE7fF298hOD5EKB2zhpdsiBMOma' WHERE `user_type`='ENTERPRISE';

-- ============================================================================
-- 注册申请（企业 / 第三方核查机构：省级初审 → 国家终审 → 开通账号）
-- 省级、国家级监管账号由平台统一维护，不开放注册。
-- ============================================================================
CREATE TABLE IF NOT EXISTS `sys_register_apply` (
  `id`                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `apply_no`          VARCHAR(64)  NOT NULL COMMENT '受理编号(REG-yyyyMMdd-xxxxxx)',
  `org_type`          VARCHAR(20)  NOT NULL COMMENT '申请类型: ENTERPRISE企业/AGENCY第三方核查机构',
  `org_name`          VARCHAR(128) NOT NULL COMMENT '机构全称',
  `short_name`        VARCHAR(64)  DEFAULT NULL COMMENT '机构简称',
  `org_code`          VARCHAR(64)  DEFAULT NULL COMMENT '统一社会信用代码',
  `legal_person`      VARCHAR(64)  DEFAULT NULL COMMENT '法定代表人',
  `contact_name`      VARCHAR(64)  NOT NULL COMMENT '联系人',
  `contact_phone`     VARCHAR(32)  NOT NULL COMMENT '联系电话（进度查询凭据）',
  `email`             VARCHAR(128) DEFAULT NULL COMMENT '联系邮箱',
  `province`          VARCHAR(32)  DEFAULT '贵州省' COMMENT '省',
  `city`              VARCHAR(32)  DEFAULT NULL COMMENT '市/州',
  `district`          VARCHAR(32)  DEFAULT NULL COMMENT '区/县',
  `address`           VARCHAR(255) DEFAULT NULL COMMENT '详细地址',
  `industry_type`     VARCHAR(64)  DEFAULT NULL COMMENT '行业分类',
  `industry_code`     VARCHAR(32)  DEFAULT NULL COMMENT '国民经济行业代码',
  `license_file_id`   BIGINT UNSIGNED DEFAULT NULL COMMENT '营业执照/资质文件id(sys_file)',
  `username`          VARCHAR(64)  NOT NULL COMMENT '申请登录账号',
  `password_hash`     VARCHAR(255) NOT NULL COMMENT 'BCrypt 密码哈希（不存明文）',
  `real_name`         VARCHAR(64)  DEFAULT NULL COMMENT '账号使用人姓名',
  `status`            VARCHAR(24)  NOT NULL DEFAULT 'PENDING_PROVINCE'
                      COMMENT 'PENDING_PROVINCE待省级/PENDING_NATIONAL待国家/APPROVED已通过/REJECTED已驳回',
  `province_opinion`  VARCHAR(500) DEFAULT NULL COMMENT '省级初审意见',
  `province_by`       BIGINT UNSIGNED DEFAULT NULL COMMENT '省级审批人id',
  `province_by_name`  VARCHAR(64)  DEFAULT NULL COMMENT '省级审批人姓名',
  `province_time`     DATETIME     DEFAULT NULL COMMENT '省级审批时间',
  `national_opinion`  VARCHAR(500) DEFAULT NULL COMMENT '国家终审意见',
  `national_by`       BIGINT UNSIGNED DEFAULT NULL COMMENT '国家终审人id',
  `national_by_name`  VARCHAR(64)  DEFAULT NULL COMMENT '国家终审人姓名',
  `national_time`     DATETIME     DEFAULT NULL COMMENT '国家终审时间',
  `org_id`            BIGINT UNSIGNED DEFAULT NULL COMMENT '通过后创建的机构id',
  `user_id`           BIGINT UNSIGNED DEFAULT NULL COMMENT '通过后创建的用户id',
  `hash_chain_seq`    BIGINT       DEFAULT NULL COMMENT '最近一次上链区块序号',
  `create_time`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_reg_apply_no` (`apply_no`),
  KEY `idx_reg_status` (`status`),
  KEY `idx_reg_username` (`username`),
  KEY `idx_reg_phone` (`contact_phone`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='企业/核查机构注册申请（省级初审→国家终审）';

INSERT IGNORE INTO `sys_register_apply`
(`id`,`apply_no`,`org_type`,`org_name`,`short_name`,`org_code`,`legal_person`,`contact_name`,`contact_phone`,`email`,
 `province`,`city`,`district`,`address`,`industry_type`,`industry_code`,`username`,`password_hash`,`real_name`,
 `status`,`province_opinion`,`province_by`,`province_by_name`,`province_time`,`create_time`,`update_time`)
VALUES
(9001,'REG-20261128-009001','ENTERPRISE','贵州黔碳新材料科技有限公司','黔碳新材料','91520100MA6GXL2026','周启明','周启明','13800001111','zhouqm@qnt-carbon.cn',
 '贵州省','贵阳市','观山湖区','贵阳市观山湖区数博大道 88 号','新能源材料','C3985','qntnew','$2a$10$hT.60lWFF1xaGBshpSiQFOSRkrrE7fF298hOD5EKB2zhpdsiBMOma','周启明',
 'PENDING_PROVINCE',NULL,NULL,NULL,NULL,'2026-11-28 09:20:00','2026-11-28 09:20:00'),
(9002,'REG-20261127-009002','AGENCY','西南绿色核查认证有限公司','西南绿核','91520000MA6GXL9002','罗文清','罗文清','13900002222','luowq@sw-greenverify.cn',
 '贵州省','贵阳市','南明区','贵阳市南明区花果园国际金融街 2 号楼','第三方核查','M7450','qnjgnew','$2a$10$yA2cuMy8L7jYzv2GUC2uSOQlElUiMdxGSDFeO4GboiR0ugJHCHGWm','罗文清',
 'PENDING_NATIONAL','机构资质与核查员名单齐全，同意报国家终审',2,'李处长','2026-11-28 14:05:00','2026-11-27 10:15:00','2026-11-28 14:05:00'),
(9003,'REG-20261129-009003','AGENCY','黔中碳计检测技术有限公司','黔中碳计','91520100MA6GXL9003','杨晓岚','杨晓岚','13700003333','yangxl@qzcarbon.cn',
 '贵州省','贵阳市','白云区','贵阳市白云区云环路 66 号','检验检测','M7461','qnjgnew2','$2a$10$yA2cuMy8L7jYzv2GUC2uSOQlElUiMdxGSDFeO4GboiR0ugJHCHGWm','杨晓岚',
 'PENDING_PROVINCE',NULL,NULL,NULL,NULL,'2026-11-29 11:40:00','2026-11-29 11:40:00'),
(9005,'REG-20261129-009005','ENTERPRISE','贵州黔磷循环科技有限公司','黔磷循环','91520300MA6GXL9005','郑海','郑海','13500005555','zhenghai@qianlin-cycle.cn',
 '贵州省','遵义市','播州区','遵义市播州区和平工业园区循环大道 9 号','磷化工','C2622','qnlinnew','$2a$10$hT.60lWFF1xaGBshpSiQFOSRkrrE7fF298hOD5EKB2zhpdsiBMOma','郑海',
 'PENDING_NATIONAL','材料完整，同意报国家终审',2,'李处长','2026-11-29 16:20:00','2026-11-28 15:10:00','2026-11-29 16:20:00');
