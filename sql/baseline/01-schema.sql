-- ============================================================================
-- 黔能碳溯 · 最终数据库结构快照
-- 来源：init.sql + patch_2026-11-29_phase23.sql + patch_2026-11-29_quickwins.sql
--      + patch_2026-11-30_register.sql + seed_ceads_emission_data.sql
-- 共 64 张表（63 业务表 + qnct_schema_version）的最终 DDL；不建库、不删表、不灌入种子数据。
-- ============================================================================

CREATE TABLE IF NOT EXISTS `qnct_schema_version` (
  `id`                 BIGINT UNSIGNED NOT NULL COMMENT '固定主键',
  `schema_version`     VARCHAR(32) NOT NULL COMMENT '结构脚本版本',
  `base_data_version`  VARCHAR(32) NOT NULL COMMENT '基础数据脚本版本',
  `demo_seed_version`  VARCHAR(32) NOT NULL COMMENT '演示数据脚本版本',
  `initialized_at`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '初始化完成时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='数据库脚本版本元数据表';

CREATE TABLE IF NOT EXISTS `sys_org` (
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

CREATE TABLE IF NOT EXISTS `sys_user` (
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

CREATE TABLE IF NOT EXISTS `sys_role` (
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

CREATE TABLE IF NOT EXISTS `sys_permission` (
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

CREATE TABLE IF NOT EXISTS `sys_user_role` (
  `id`      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '用户id',
  `role_id` BIGINT UNSIGNED NOT NULL COMMENT '角色id',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_role` (`user_id`,`role_id`),
  KEY `idx_ur_role` (`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户-角色关联表';

CREATE TABLE IF NOT EXISTS `sys_role_permission` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `role_id`       BIGINT UNSIGNED NOT NULL COMMENT '角色id',
  `permission_id` BIGINT UNSIGNED NOT NULL COMMENT '权限id',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_perm` (`role_id`,`permission_id`),
  KEY `idx_rp_perm` (`permission_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='角色-权限关联表';

CREATE TABLE IF NOT EXISTS `sys_dict_type` (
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

CREATE TABLE IF NOT EXISTS `sys_dict_item` (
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

CREATE TABLE IF NOT EXISTS `sys_config` (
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

CREATE TABLE IF NOT EXISTS `sys_notification` (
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

CREATE TABLE IF NOT EXISTS `sys_file` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `org_id`       BIGINT UNSIGNED DEFAULT NULL COMMENT '所属机构id',
  `user_id`      BIGINT UNSIGNED DEFAULT NULL COMMENT '上传人id',
  `file_name`    VARCHAR(255) NOT NULL COMMENT '原始文件名',
  `file_path`    VARCHAR(500) NOT NULL COMMENT '存储路径/OSS Key',
  `file_type`    VARCHAR(64)  DEFAULT NULL COMMENT '文件类型: IMAGE/PDF/DOCX/ZIP/XLSX',
  `file_size`    BIGINT UNSIGNED DEFAULT 0 COMMENT '文件大小(字节)',
  `md5`          CHAR(32)     DEFAULT NULL COMMENT 'MD5摘要',
  `sha256`       CHAR(64)     DEFAULT NULL COMMENT 'SHA-256摘要',
  `storage_type` VARCHAR(16)  NOT NULL DEFAULT 'LOCAL' COMMENT 'LOCAL本地/OSS',
  `bucket`       VARCHAR(128) DEFAULT NULL COMMENT 'OSS Bucket',
  `biz_type`     VARCHAR(32)  DEFAULT NULL COMMENT '业务来源: LAB_REPORT/CHECKIN_PHOTO/REPORT_FILE/PACKAGE...',
  `biz_id`       BIGINT UNSIGNED DEFAULT NULL COMMENT '关联业务id',
  `create_time`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `deleted`      TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_file_biz` (`biz_type`,`biz_id`),
  KEY `idx_file_md5` (`md5`),
  KEY `idx_file_sha256` (`sha256`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='文件表';

CREATE TABLE IF NOT EXISTS `sys_audit_log` (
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

CREATE TABLE IF NOT EXISTS `sys_audit_snapshot` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `audit_log_id`   BIGINT UNSIGNED NOT NULL COMMENT '关联 sys_audit_log.id',
  `resource_type`  VARCHAR(64)  NOT NULL COMMENT '资源类型: SYS_USER/EMISSION_FACTOR/CBAM_CERTIFICATE...',
  `resource_key`   VARCHAR(128) DEFAULT NULL COMMENT '资源业务键: id/passport_no/cert_no...',
  `operation`      VARCHAR(64)  DEFAULT NULL COMMENT 'UPDATE/DELETE/CREATE...',
  `before_json`    MEDIUMTEXT   DEFAULT NULL COMMENT '修改前快照(JSON, 已脱敏)',
  `after_json`     MEDIUMTEXT   DEFAULT NULL COMMENT '修改后快照(JSON, 已脱敏)',
  `changed_fields` VARCHAR(1024) DEFAULT NULL COMMENT '变更字段, 逗号分隔',
  `trace_id`       VARCHAR(64)  DEFAULT NULL COMMENT '请求链路 traceId',
  `create_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_audit_log_id` (`audit_log_id`),
  KEY `idx_audit_snapshot_resource` (`resource_type`,`resource_key`),
  KEY `idx_audit_snapshot_trace` (`trace_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='审计字段级变更快照';

CREATE TABLE IF NOT EXISTS `sys_hash_chain` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `block_seq`     BIGINT UNSIGNED NOT NULL COMMENT '链上序号(全局递增)',
  `prev_hash`     CHAR(64) NOT NULL COMMENT '前一区块哈希(SHA256), 创世块为全0',
  `data_hash`     CHAR(64) NOT NULL COMMENT '本区块数据哈希',
  `biz_type`      VARCHAR(32) NOT NULL COMMENT '业务类型: CARBON_RESULT/CARBON_REPORT/PASSPORT/PACKAGE',
  `biz_id`        BIGINT UNSIGNED NOT NULL COMMENT '业务id',
  `biz_no`        VARCHAR(64) DEFAULT NULL COMMENT '业务编号(冗余便于检索)',
  `payload_json`  LONGTEXT DEFAULT NULL COMMENT '存证摘要载荷(关键字段快照)',
  `operator_id`   BIGINT UNSIGNED DEFAULT NULL COMMENT '触发操作人id',
  `create_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上链时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_chain_seq` (`block_seq`),
  UNIQUE KEY `uk_chain_biz` (`biz_type`,`biz_id`,`block_seq`),
  KEY `idx_chain_biz` (`biz_type`,`biz_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='哈希链防篡改存证表';

CREATE TABLE IF NOT EXISTS `sys_server_metric` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `metric_type`    VARCHAR(32) NOT NULL COMMENT '指标类型: CPU/MEM/DISK/ONLINE_USER/API_QPS',
  `metric_value`   DECIMAL(16,4) DEFAULT NULL COMMENT '指标值',
  `metric_detail`  JSON DEFAULT NULL COMMENT '明细(JSON)',
  `collect_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '采集时间',
  PRIMARY KEY (`id`),
  KEY `idx_metric_type_time` (`metric_type`,`collect_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统监控指标表';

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

CREATE TABLE IF NOT EXISTS `ent_product` (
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

CREATE TABLE IF NOT EXISTS `ent_facility` (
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

CREATE TABLE IF NOT EXISTS `ent_activity_data` (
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

CREATE TABLE IF NOT EXISTS `lab_report` (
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
  `vision_engine`   VARCHAR(16) DEFAULT NULL COMMENT '视觉引擎: QWEN_VL/GPT4V/PADDLE_NONE',
  `vision_model`    VARCHAR(64) DEFAULT NULL COMMENT '视觉模型名: qwen-vl-plus...',
  `vision_prompt`   VARCHAR(500) DEFAULT NULL COMMENT '读图提示词快照',
  `ocr_result_json` JSON DEFAULT NULL COMMENT 'OCR原始结构化结果',
  `raw_result_json` JSON DEFAULT NULL COMMENT '大模型原始返回',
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

CREATE TABLE IF NOT EXISTS `lab_report_item` (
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

CREATE TABLE IF NOT EXISTS `sc_supplier` (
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

CREATE TABLE IF NOT EXISTS `sc_material_flow` (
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

CREATE TABLE IF NOT EXISTS `sc_collab_task` (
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

CREATE TABLE IF NOT EXISTS `emission_factor` (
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

CREATE TABLE IF NOT EXISTS `carbon_task` (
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

CREATE TABLE IF NOT EXISTS `carbon_result_item` (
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

CREATE TABLE IF NOT EXISTS `carbon_report` (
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

CREATE TABLE IF NOT EXISTS `data_package` (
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

CREATE TABLE IF NOT EXISTS `data_package_item` (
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

CREATE TABLE IF NOT EXISTS `passport_application` (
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

CREATE TABLE IF NOT EXISTS `carbon_passport` (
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

CREATE TABLE IF NOT EXISTS `ai_conversation` (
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

CREATE TABLE IF NOT EXISTS `ai_message` (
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

CREATE TABLE IF NOT EXISTS `ocr_task` (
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

CREATE TABLE IF NOT EXISTS `gov_review_task` (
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

CREATE TABLE IF NOT EXISTS `gov_anomaly_alert` (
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

CREATE TABLE IF NOT EXISTS `gov_inspection_task` (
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

CREATE TABLE IF NOT EXISTS `gov_checkin_record` (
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

CREATE TABLE IF NOT EXISTS `agency_review` (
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

CREATE TABLE IF NOT EXISTS `ent_logistics_trip` (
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

CREATE TABLE IF NOT EXISTS `fin_credit_profile` (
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

CREATE TABLE IF NOT EXISTS `fin_credit_apply` (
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

CREATE TABLE IF NOT EXISTS `sc_supplier_contract` (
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

CREATE TABLE IF NOT EXISTS `gov_approval_letter` (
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

CREATE TABLE IF NOT EXISTS `gov_summary_snapshot` (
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

CREATE TABLE IF NOT EXISTS `sys_api_invoke_log` (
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

CREATE TABLE IF NOT EXISTS `sys_verify_log` (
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

CREATE TABLE IF NOT EXISTS `ent_rectify_issue` (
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

CREATE TABLE IF NOT EXISTS `ent_rectify_budget` (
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

CREATE TABLE IF NOT EXISTS `nat_final_issue` (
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

CREATE TABLE IF NOT EXISTS `nat_mutual_scan` (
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

CREATE TABLE IF NOT EXISTS `nat_blacklist` (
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

CREATE TABLE IF NOT EXISTS `nat_tariff_rule` (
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

-- ----------------------------------------------------------------------------
-- CEADS 国家/省级排放数据（V5 新增，来自 seed_ceads_emission_data.sql）
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `nat_emission_year` (
  `year`         INT NOT NULL COMMENT '年份',
  `emission_mt`  DECIMAL(18,3) NOT NULL COMMENT '全国排放量(百万吨 CO2e)',
  `source`       VARCHAR(64) NOT NULL DEFAULT 'CEADs apparent inventory (1997-2022)' COMMENT '数据来源',
  `update_time`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`year`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='全国年度排放总量（CEADS）';

CREATE TABLE IF NOT EXISTS `prov_emission_year` (
  `province`     VARCHAR(32) NOT NULL COMMENT '省份/直辖市',
  `year`         INT NOT NULL COMMENT '年份',
  `emission_mt`  DECIMAL(18,3) NOT NULL COMMENT '省级排放量(百万吨 CO2e)',
  PRIMARY KEY (`province`,`year`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='省级年度排放（CEADS）';

CREATE TABLE IF NOT EXISTS `nat_sector_emission` (
  `year`         INT NOT NULL COMMENT '年份',
  `sector`       VARCHAR(160) NOT NULL COMMENT '行业（分类参照 CEADS）',
  `emission_mt`  DECIMAL(18,3) NOT NULL COMMENT '行业排放量(百万吨 CO2e)',
  PRIMARY KEY (`year`,`sector`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='全国分行业年度排放（CEADS）';
