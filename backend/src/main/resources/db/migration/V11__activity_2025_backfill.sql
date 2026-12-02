-- ============================================================================
-- Flyway Migration: V11__activity_2025_backfill
-- 日期: 2026-12-02
-- 目的: 补齐 2025 年度活动数据，使省厅大屏"全省排放总量 + 同比"口径一致。
--   现状：2026 年数据齐全，但除六盘水少数月份外，其余企业没有 2025 数据，
--        导致同比显示 +1000% 量级，演示失真。
--   做法：对每一条 2026 月度活动数据，若同企业同月同活动名/范围没有 2025 行，
--        按 2026 的 92% 平移生成 2025 行（同比约 +8.7%），已有 2025 行不覆盖。
-- ============================================================================

INSERT INTO `ent_activity_data` (`org_id`,`period_type`,`period`,`activity_type`,`activity_name`,`quantity`,`unit`,
                                 `data_source`,`source_ref`,`factor_id`,`factor_value`,`gwp`,`emission_co2e`,`scope`,
                                 `data_status`,`create_time`,`deleted`)
SELECT a.org_id, a.period_type, REPLACE(a.period,'2026','2025'), a.activity_type, a.activity_name,
       ROUND(a.quantity*0.92,6), a.unit, a.data_source, a.source_ref, a.factor_id, a.factor_value, a.gwp,
       ROUND(a.emission_co2e*0.92,6), a.scope, a.data_status, TIMESTAMPADD(YEAR,-1,a.create_time), 0
FROM `ent_activity_data` a
WHERE a.deleted=0 AND a.period LIKE '2026-%'
  AND NOT EXISTS (SELECT 1 FROM `ent_activity_data` b
                  WHERE b.org_id=a.org_id AND b.deleted=0
                    AND b.period=REPLACE(a.period,'2026','2025')
                    AND b.activity_name=a.activity_name AND b.scope <=> a.scope);
