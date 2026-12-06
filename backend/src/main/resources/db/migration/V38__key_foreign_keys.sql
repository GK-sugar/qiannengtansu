-- ============================================================================
-- Flyway Migration: V38__key_foreign_keys
-- 目的: 修复 issue #37 的关键链路外键缺失
--
-- 前置：V34 已修复物流悬空引用，V36 已回填活动数据 product_id。
-- 外键统一 ON DELETE RESTRICT：应用层使用软删除，不做级联物理删除。
-- ============================================================================

ALTER TABLE `passport_application`
  ADD CONSTRAINT `fk_app_product` FOREIGN KEY (`product_id`) REFERENCES `ent_product` (`id`) ON DELETE RESTRICT,
  ADD CONSTRAINT `fk_app_package` FOREIGN KEY (`data_package_id`) REFERENCES `data_package` (`id`) ON DELETE RESTRICT;

ALTER TABLE `carbon_report`
  ADD CONSTRAINT `fk_report_product` FOREIGN KEY (`product_id`) REFERENCES `ent_product` (`id`) ON DELETE RESTRICT,
  ADD CONSTRAINT `fk_report_file` FOREIGN KEY (`report_file_id`) REFERENCES `sys_file` (`id`) ON DELETE RESTRICT;

ALTER TABLE `carbon_passport`
  ADD CONSTRAINT `fk_passport_app` FOREIGN KEY (`application_id`) REFERENCES `passport_application` (`id`) ON DELETE RESTRICT;

ALTER TABLE `agency_review`
  ADD CONSTRAINT `fk_agency_review_app` FOREIGN KEY (`application_id`) REFERENCES `passport_application` (`id`) ON DELETE RESTRICT;

ALTER TABLE `data_package_item`
  ADD CONSTRAINT `fk_pkg_item_package` FOREIGN KEY (`package_id`) REFERENCES `data_package` (`id`) ON DELETE RESTRICT;

ALTER TABLE `ent_activity_data`
  ADD CONSTRAINT `fk_activity_product` FOREIGN KEY (`product_id`) REFERENCES `ent_product` (`id`) ON DELETE RESTRICT,
  ADD CONSTRAINT `fk_activity_factor` FOREIGN KEY (`factor_id`) REFERENCES `emission_factor` (`id`) ON DELETE RESTRICT;

ALTER TABLE `ent_logistics_trip`
  ADD CONSTRAINT `fk_trip_flow` FOREIGN KEY (`sc_flow_id`) REFERENCES `sc_material_flow` (`id`) ON DELETE RESTRICT;

ALTER TABLE `ent_cbam_declaration`
  ADD CONSTRAINT `fk_cbam_decl_installation` FOREIGN KEY (`installation_id`) REFERENCES `ent_cbam_installation` (`id`) ON DELETE RESTRICT;
