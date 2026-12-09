-- ============================================================================
-- Mock / 演示数据清理脚本（手工执行，勿放入 Flyway）
-- ============================================================================
-- 用途：需要"干净库"重新起盘时，清空业务演示数据，保留账号体系与基础配置。
-- 适用版本：V45 及以后（V45 已删除 ent_facility / ent_rectify_budget /
--           sc_supplier_contract / sys_server_metric 四张空壳表，脚本不再引用）。
--
-- ⚠️ 执行前必读：
--   1) 本脚本会清空全部业务数据（活动数据、报告、护照、CBAM、供应链、整改、
--      哈希链存证等）。执行前先备份数据库：
--      deploy/backup.ps1  或  mysqldump -uroot -p qnct > qnct_backup_$(date).sql
--   2) 保留内容：sys_user / sys_user_role / sys_org（账号与登录）、sys_role 与
--      权限表、sys_dict_*（字典）、sys_config、V2 基础因子、methodology_library /
--      policy_document / compliance_calendar / energy_benchmark / ref_cn_product /
--      sc_scope3_rule（V6-V8 标准库种子）、sys_api_key。
--      注意：公开默认口令演示账号会在脚本末尾统一置为 DISABLED；生产首启请用
--      APP_BOOTSTRAP_ADMIN_PASSWORD（≥12 位）引导 superadmin 密码。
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
TRUNCATE TABLE carbon_report;
TRUNCATE TABLE carbon_passport;
TRUNCATE TABLE passport_application;
TRUNCATE TABLE agency_review;
TRUNCATE TABLE data_package;
TRUNCATE TABLE data_package_item;
TRUNCATE TABLE ent_product;
TRUNCATE TABLE ent_product_footprint;
TRUNCATE TABLE lab_report;
TRUNCATE TABLE lab_report_item;
TRUNCATE TABLE ent_vam_record;
TRUNCATE TABLE ent_evidence_chain;

-- 监管/核查/整改链路
TRUNCATE TABLE gov_review_task;
TRUNCATE TABLE gov_inspection_task;
TRUNCATE TABLE gov_verification_finding;
TRUNCATE TABLE gov_approval_letter;
TRUNCATE TABLE gov_checkin_record;
TRUNCATE TABLE gov_anomaly_alert;
TRUNCATE TABLE ent_rectify_issue;
TRUNCATE TABLE nat_final_issue;
TRUNCATE TABLE nat_tariff_rule;
TRUNCATE TABLE nat_mutual_scan;
TRUNCATE TABLE nat_blacklist;

-- 供应链 / 物流 / CBAM / 履约 / 金融
TRUNCATE TABLE sc_supplier;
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
TRUNCATE TABLE sys_audit_snapshot;
TRUNCATE TABLE sys_api_invoke_log;
TRUNCATE TABLE sys_notification;
TRUNCATE TABLE sys_file;

-- 注册申请（保留账号，清申请记录）
TRUNCATE TABLE sys_register_apply;

-- 业务编号序列重置，保证清理后从 1 重新开始
UPDATE sys_chain_sequence SET next_seq = 1 WHERE id = 1;
TRUNCATE TABLE cbam_cert_sequence;

-- 演示账号：禁用全部公开默认口令账号（含 superadmin）
-- 生产首启用 APP_BOOTSTRAP_ADMIN_PASSWORD 引导；开发环境可手工重置密码后重新启用。
UPDATE sys_user
SET status = 'DISABLED', update_time = NOW()
WHERE username IN (
  'superadmin', 'gov', 'gov2', 'gov3', 'agency', 'national',
  'enterprise', 'ent2', 'ent3', 'ent4', 'ent5', 'ent6', 'ent7',
  'ent8', 'ent9', 'ent10', 'ent11', 'ent12'
);

SET FOREIGN_KEY_CHECKS = 1;

-- ----------------------------------------------------------------------------
-- 可选：清理企业自定义排放因子（默认不执行，取消注释使用）
-- ----------------------------------------------------------------------------
-- DELETE FROM emission_factor WHERE owner_org_id IS NOT NULL;

-- 清理后校验：业务表应为 0 行，演示账号应为 DISABLED
-- SELECT COUNT(*) AS activity FROM ent_activity_data;
-- SELECT username, status FROM sys_user WHERE username IN ('superadmin','enterprise','gov','agency','national');
