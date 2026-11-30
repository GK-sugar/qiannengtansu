-- ============================================================================
-- 增量：企业 / 第三方核查机构注册申请（省级初审 → 国家终审 → 开通账号）
-- 说明：省级、国家级监管账号由平台统一维护，不开放注册。
-- 本脚本仅新增表与演示申请，不改动既有业务数据；重复执行只会补齐缺失内容。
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

-- 演示申请：一条待省级、一条待国家、一条待省级（核查机构）
-- 口令哈希沿用演示口令：企业 ent888 / 核查机构 agency888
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
