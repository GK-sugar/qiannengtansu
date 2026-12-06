-- ============================================================================
-- Flyway Migration: V36__activity_product_backfill
-- 目的: 修复 issue #59 —— 历史活动数据缺少 product_id
--
-- 回填优先级：
--   1. facility_id 对应的 ent_facility.product_id；
--   2. 同 org + period 仅有一个 carbon_report.product_id 时使用该产品；
--   3. 否则使用企业主产品（annual_output 最大，id 最小）。
-- 仍无法归属的行保留 NULL，报告按产品严格过滤时不会计入任何产品。
-- ============================================================================

-- 1) 通过设施归属回填
UPDATE `ent_activity_data` a
JOIN `ent_facility` f ON f.`id` = a.`facility_id` AND f.`deleted` = 0
SET a.`product_id` = f.`product_id`
WHERE a.`product_id` IS NULL
  AND a.`deleted` = 0
  AND f.`product_id` IS NOT NULL;

-- 2) 同 org + period 只有一个已归档产品时按报告产品回填
UPDATE `ent_activity_data` a
JOIN (
  SELECT `org_id`, `period`, MIN(`product_id`) AS `product_id`
  FROM `carbon_report`
  WHERE `deleted` = 0 AND `product_id` IS NOT NULL
  GROUP BY `org_id`, `period`
  HAVING COUNT(DISTINCT `product_id`) = 1
) r ON r.`org_id` = a.`org_id` AND r.`period` = a.`period`
SET a.`product_id` = r.`product_id`
WHERE a.`product_id` IS NULL
  AND a.`deleted` = 0;

-- 3) 其余按企业主产品回填（年产量最大，id 最小）
UPDATE `ent_activity_data` a
JOIN (
  SELECT p.`org_id`, MIN(p.`id`) AS `product_id`
  FROM `ent_product` p
  JOIN (
    SELECT `org_id`, MAX(`annual_output`) AS `max_output`
    FROM `ent_product`
    WHERE `deleted` = 0
    GROUP BY `org_id`
  ) m ON m.`org_id` = p.`org_id` AND m.`max_output` = p.`annual_output`
  WHERE p.`deleted` = 0
  GROUP BY p.`org_id`
) p ON p.`org_id` = a.`org_id`
SET a.`product_id` = p.`product_id`
WHERE a.`product_id` IS NULL
  AND a.`deleted` = 0;
