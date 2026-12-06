-- ============================================================================
-- Flyway Migration: V32__carbon_report_archive_key
-- 目的: 修复 issue #11 —— 核算报告按 (org_id, product_id, period) 唯一归档
--
-- 1) 先清理历史重复归档：同一企业/产品/期间的报告只保留一条。
--    优先级：未删除 > 已删除；PUBLISHED > 其他状态；id 大 > id 小。
--    旧版 INSERT 列值不匹配会直接 500，正常不会产生自动归档；这里主要防御
--    手工 SQL 或历史环境遗留的重复行。
-- 2) 增加唯一键，配合 ReportController 的 INSERT ... ON DUPLICATE KEY UPDATE，
--    保证并发下载也不会写出重复的 carbon_report。
-- ============================================================================

DELETE r FROM `carbon_report` r
JOIN (
  SELECT id FROM (
    SELECT id,
           ROW_NUMBER() OVER (
             PARTITION BY org_id, COALESCE(product_id, 0), period
             ORDER BY deleted ASC, (status = 'PUBLISHED') DESC, id DESC
           ) AS rn
    FROM `carbon_report`
  ) ranked
  WHERE rn > 1
) dup ON dup.id = r.id;

ALTER TABLE `carbon_report`
  ADD UNIQUE KEY `uk_report_org_product_period` (`org_id`, `product_id`, `period`);
