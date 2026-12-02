-- ============================================================================
-- Flyway Migration: V17__drop_unused_tables
-- 日期: 2026-12-02
-- 目的: 清理已被现有实现取代、且无任何代码读写的表（P2-7）
--   - gov_summary_snapshot：大屏改为实时聚合，快照表不再使用
--   - ocr_task：化验单识别任务未落库，由 lab_report 承载
--   - carbon_task / carbon_result_item：核算批次模型未使用，核算以 activity + carbon_report 完成
-- 保留：ai_conversation / ai_message（AI 历史）、ent_facility（设施档案）、
--       sc_supplier_contract（合同）、sys_permission / sys_role_permission（动态菜单底座）、
--       sys_verify_log（验真日志）——作为后续功能预留。
-- ============================================================================

DROP TABLE IF EXISTS `gov_summary_snapshot`;
DROP TABLE IF EXISTS `ocr_task`;
DROP TABLE IF EXISTS `carbon_task`;
DROP TABLE IF EXISTS `carbon_result_item`;
