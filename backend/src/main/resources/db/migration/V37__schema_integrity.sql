-- ============================================================================
-- Flyway Migration: V37__schema_integrity
-- 目的: 修复 issue #37 中不依赖外键的 schema 完整性问题
--   - 12 张 utf8mb4_0900_ai_ci 表统一为 utf8mb4_unicode_ci
--   - carbon_report.task_id 已无目标表，改为可空并置 NULL
--   - 补关键关联索引；删除被更长索引覆盖的前缀冗余索引
-- ============================================================================

-- 1) 统一 collation
ALTER TABLE `cbam_certificate` CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
ALTER TABLE `cbam_verification_report` CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
ALTER TABLE `compliance_calendar` CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
ALTER TABLE `energy_benchmark` CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
ALTER TABLE `methodology_library` CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
ALTER TABLE `nat_emission_year` CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
ALTER TABLE `nat_sector_emission` CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
ALTER TABLE `policy_document` CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
ALTER TABLE `prov_emission_year` CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
ALTER TABLE `ref_cn_product` CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
ALTER TABLE `sc_scope3_rule` CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
ALTER TABLE `sys_api_key` CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

-- 2) carbon_task 已在 V17 删除，task_id 不再指向任何表
ALTER TABLE `carbon_report`
  MODIFY `task_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '历史核算任务id(已废弃)';
UPDATE `carbon_report` SET `task_id` = NULL WHERE `task_id` IS NOT NULL;

-- 3) 补关键关联索引（后续外键可复用）
ALTER TABLE `passport_application` ADD KEY `idx_app_package` (`data_package_id`);
ALTER TABLE `passport_application` ADD KEY `idx_app_product` (`product_id`);
ALTER TABLE `carbon_passport` ADD KEY `idx_passport_app` (`application_id`);
ALTER TABLE `carbon_report` ADD KEY `idx_report_file` (`report_file_id`);
ALTER TABLE `ent_activity_data` ADD KEY `idx_activity_factor` (`factor_id`);
ALTER TABLE `ent_logistics_trip` ADD KEY `idx_trip_flow` (`sc_flow_id`);
ALTER TABLE `ent_cbam_declaration` ADD KEY `idx_cbam_decl_inst` (`installation_id`);

-- 4) 删除被更长索引覆盖的前缀冗余索引
ALTER TABLE `energy_benchmark` DROP INDEX `idx_industry`;
ALTER TABLE `ent_product` DROP INDEX `idx_product_org`;
ALTER TABLE `sys_dict_item` DROP INDEX `idx_dict_item_code`;
ALTER TABLE `sys_hash_chain` DROP INDEX `idx_chain_biz`;
