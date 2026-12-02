-- ============================================================================
-- Mock / 演示数据清理脚本（手工执行，勿放入 Flyway）
-- ============================================================================
-- 用途：需要"干净库"重新起盘时，清空业务演示数据，保留账号体系与基础配置。
--
-- ⚠️ 执行前必读：
--   1) 本脚本会清空全部业务数据（活动数据、报告、护照、CBAM、供应链、整改、
--      哈希链存证等）。执行前先备份数据库：
--      deploy/backup.ps1  或  mysqldump -uroot -p qnct > qnct_backup_$(date).sql
--   2) 保留内容：sys_user / sys_user_role / sys_org（账号与登录）、sys_role 与
--      权限表、sys_dict_*（字典）、sys_config、V2 基础因子、methodology_library /
--      policy_document / compliance_calendar / energy_benchmark / ref_cn_product /
--      sc_scope3_rule（V6-V8 标准库种子）、sys_api_key。
--   3) sys_hash_chain 清空后，应用在下一次上链时会自动重建创世块（GENESIS），
--      启动验链从新创世块开始；旧存证随业务数据一并作废，属预期行为。
--   4) sys_file 仅清登记记录，磁盘 uploads/ 目录下的历史文件仍存在，
--      需要时可手工清理 backend/uploads/（或保留也无碍）。
--   5) emission_factor 不整表清空：V2 平台基础因子保留；如需清理企业自定义因子，
--      取消最后一节注释执行。
--
-- 执行：mysql -uroot -p qnct < cleanup_demo_data.sql
-- ============================================================================

SET FOREIGN_KEY_CHECKS = 0;

-- 业务核心表
TRUNCATE TABLE ent_activity_data;
TRUNCATE TABLE carbon_task;
TRUNCATE TABLE carbon_result_item;
TRUNCATE TABLE carbon_report;
TRUNCATE TABLE carbon_passport;
TRUNCATE TABLE passport_application;
TRUNCATE TABLE agency_review;
TRUNCATE TABLE data_package;
TRUNCATE TABLE data_package_item;
TRUNCATE TABLE ent_product;
TRUNCATE TABLE ent_product_footprint;
TRUNCATE TABLE ent_facility;
TRUNCATE TABLE lab_report;
TRUNCATE TABLE lab_report_item;
TRUNCATE TABLE ocr_task;
TRUNCATE TABLE ent_vam_record;

-- 监管/核查/整改链路
TRUNCATE TABLE gov_review_task;
TRUNCATE TABLE gov_inspection_task;
TRUNCATE TABLE gov_verification_finding;
TRUNCATE TABLE gov_approval_letter;
TRUNCATE TABLE gov_checkin_record;
TRUNCATE TABLE gov_anomaly_alert;
TRUNCATE TABLE gov_summary_snapshot;
TRUNCATE TABLE ent_rectify_issue;
TRUNCATE TABLE ent_rectify_budget;
TRUNCATE TABLE nat_final_issue;
TRUNCATE TABLE nat_tariff_rule;
TRUNCATE TABLE nat_mutual_scan;
TRUNCATE TABLE nat_blacklist;

-- 供应链 / 物流 / CBAM / 履约 / 金融
TRUNCATE TABLE sc_supplier;
TRUNCATE TABLE sc_supplier_contract;
TRUNCATE TABLE sc_material_flow;
TRUNCATE TABLE sc_collab_task;
TRUNCATE TABLE ent_logistics_trip;
TRUNCATE TABLE ent_cbam_declaration;
TRUNCATE TABLE ent_cbam_installation;
TRUNCATE TABLE cbam_verification_report;
TRUNCATE TABLE cbam_certificate;
TRUNCATE TABLE ent_carbon_account;
TRUNCATE TABLE fin_credit_profile;
TRUNCATE TABLE fin_credit_apply;

-- AI 会话
TRUNCATE TABLE ai_conversation;
TRUNCATE TABLE ai_message;

-- 存证与审计（哈希链清空后自动重建创世块）
TRUNCATE TABLE sys_hash_chain;
TRUNCATE TABLE sys_verify_log;
TRUNCATE TABLE sys_audit_log;
TRUNCATE TABLE sys_api_invoke_log;
TRUNCATE TABLE sys_server_metric;
TRUNCATE TABLE sys_notification;
TRUNCATE TABLE sys_file;

-- 注册申请（保留账号，清申请记录）
TRUNCATE TABLE sys_register_apply;

SET FOREIGN_KEY_CHECKS = 1;

-- ----------------------------------------------------------------------------
-- 可选：清理企业自定义排放因子（默认不执行，取消注释使用）
-- ----------------------------------------------------------------------------
-- DELETE FROM emission_factor WHERE owner_org_id IS NOT NULL;

-- 清理后校验：账号应保留（admin 可登录），业务表应为 0 行
-- SELECT COUNT(*) AS users FROM sys_user;
-- SELECT COUNT(*) AS activity FROM ent_activity_data;
