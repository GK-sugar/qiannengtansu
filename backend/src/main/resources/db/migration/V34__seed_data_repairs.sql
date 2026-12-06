-- ============================================================================
-- Flyway Migration: V34__seed_data_repairs
-- 目的: 修复 issue #38 中可在 SQL 层安全修正的种子数据
--   - 12 条报告 hash 非 64 位 hex
--   - 15 条物流 sc_flow_id 悬空
--   - V16 铝锭证据错挂到 LFP 报告/护照
--   - CBAM 设施与申报归属企业不一致
--   - 2025 碳账户与活动数据不一致
--   - Demo API Key hash 不是已知明文的 SHA-256
--   - 合规日历文字 deadline 无法解析
-- ============================================================================

-- 1) 报告 hash：统一为 64 位 SHA-256 hex（演示报告无原始文件，使用稳定字段生成）
UPDATE `carbon_report`
SET `hash_value` = SHA2(CONCAT(`report_no`, '|', `period`, '|', `total_co2e`), 256)
WHERE `hash_value` IS NOT NULL
  AND `hash_value` NOT REGEXP '^[0-9a-fA-F]{64}$';

-- 2) 物流：把悬空的 sc_flow_id 映射到同企业的有效物料流；无匹配则置 NULL
UPDATE `ent_logistics_trip` t
LEFT JOIN (
  SELECT `org_id`, MIN(`id`) AS `flow_id`
  FROM `sc_material_flow`
  WHERE `deleted` = 0
  GROUP BY `org_id`
) f ON f.`org_id` = t.`org_id`
SET t.`sc_flow_id` = f.`flow_id`
WHERE t.`sc_flow_id` IS NULL
   OR t.`sc_flow_id` NOT IN (SELECT `id` FROM `sc_material_flow`);

-- 3) 证据链：铝锭证据从 LFP 报告 5314 改挂原铝锭报告 5306
UPDATE `ent_evidence_chain`
SET `biz_id` = 5306, `org_id` = 1004
WHERE `biz_type` = 'REPORT'
  AND `biz_id` = 5314
  AND `ticket_no` IN ('INV-2026-AL-001', 'WL-2026-1130-002');

-- 铝锭证据从 LFP 护照 6004 改挂原铝锭护照 6016
UPDATE `ent_evidence_chain`
SET `biz_id` = 6016, `org_id` = 1004
WHERE `biz_type` = 'PASSPORT'
  AND `biz_id` = 6004
  AND `ticket_no` IN ('INV-2026-AL-VAT-008', 'WT-2026-AL-A01', 'PHOTO-PORT-001');

-- 4) CBAM：设施归属到实际企业，申报与设施保持同企业
UPDATE `ent_cbam_installation` SET `org_id` = 1005 WHERE `id` IN (1, 2);
UPDATE `ent_cbam_installation` SET `org_id` = 1011 WHERE `id` = 3;
UPDATE `ent_cbam_declaration`
SET `org_id` = 1005, `installation_id` = 1
WHERE `id` IN (1, 2, 3);
UPDATE `ent_cbam_declaration`
SET `org_id` = 1011, `installation_id` = 3
WHERE `id` = 4;

-- 5) 2025 碳账户：按活动数据重算实际排放、余额与合规状态
UPDATE `ent_carbon_account` a
JOIN (
  SELECT `org_id`, ROUND(SUM(`emission_co2e`) / 1000, 4) AS `actual_t`
  FROM `ent_activity_data`
  WHERE `deleted` = 0 AND `period` LIKE '2025-%'
  GROUP BY `org_id`
) x ON x.`org_id` = a.`org_id`
SET a.`actual_emission` = x.`actual_t`,
    a.`balance` = a.`quota` - x.`actual_t` + a.`ccer_offset`,
    a.`compliance_status` = CASE
      WHEN a.`quota` - x.`actual_t` + a.`ccer_offset` < 0 THEN 'DEFICIT'
      ELSE 'SURPLUS'
    END
WHERE a.`period_year` = 2025 AND a.`deleted` = 0;

-- 6) Demo API Key：使用文档化的 dev key 明文哈希（仅演示环境使用）
-- enterprise: qnct_demo_enterprise_2026
UPDATE `sys_api_key`
SET `api_key_hash` = 'd1087323eb2645b5a40960f30ab7dc716648fa8e48cd16f7fef4113730cca303',
    `remark` = CONCAT(IFNULL(`remark`, ''), ' | DEMO_KEY_DEV_ONLY')
WHERE `id` = 1;
-- agency: qnct_demo_agency_2026
UPDATE `sys_api_key`
SET `api_key_hash` = 'dbd0cccd4b77e938913886a4d51d23bc30fe4b518600ca5df6c8c405636216f5',
    `remark` = CONCAT(IFNULL(`remark`, ''), ' | DEMO_KEY_DEV_ONLY')
WHERE `id` = 2;

-- 7) 合规日历：文字 deadline 改为可解析的 MM-dd
UPDATE `compliance_calendar` SET `deadline_md` = '01-31' WHERE `id` = 3; -- 季度结束后 1 个月
UPDATE `compliance_calendar` SET `deadline_md` = '01-15' WHERE `id` = 5; -- 次月 15 日
UPDATE `compliance_calendar` SET `deadline_md` = '12-31' WHERE `id` = 7; -- 按欧盟年度通知（演示值）
UPDATE `compliance_calendar` SET `deadline_md` = '01-10' WHERE `id` = 9; -- 季度末后 10 日（演示值）
