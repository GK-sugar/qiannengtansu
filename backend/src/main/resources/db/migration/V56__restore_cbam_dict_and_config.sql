-- ============================================================================
-- V56: 补齐 V2 种子在旧基线库中的缺口
-- ============================================================================
-- 背景：部分既有库以 V3 为 Flyway 基线（BASELINE 3），V1–V3 文件未真正执行，
--       导致 V2 中的 CBAM 年度字典与 EUA 参考价配置缺失。
-- 处理：幂等补齐 CBAM_FACTOR_YEAR 9 个年度项与 cbam.eua.price 配置；
--       已存在的行跳过，不影响现有数据。
-- ============================================================================

INSERT INTO `sys_dict_item` (`dict_code`, `item_label`, `item_value`, `sort`, `enabled`)
SELECT `v`.`dict_code`, `v`.`item_label`, `v`.`item_value`, `v`.`sort`, `v`.`enabled`
FROM (
  SELECT 'CBAM_FACTOR_YEAR' AS `dict_code`, '2026 年 CBAM 因子 97.5%' AS `item_label`, 'CBAM_2026' AS `item_value`, 1 AS `sort`, 1 AS `enabled`
  UNION ALL SELECT 'CBAM_FACTOR_YEAR', '2027 年 CBAM 因子 95.0%', 'CBAM_2027', 2, 1
  UNION ALL SELECT 'CBAM_FACTOR_YEAR', '2028 年 CBAM 因子 90.0%', 'CBAM_2028', 3, 1
  UNION ALL SELECT 'CBAM_FACTOR_YEAR', '2029 年 CBAM 因子 77.5%', 'CBAM_2029', 4, 1
  UNION ALL SELECT 'CBAM_FACTOR_YEAR', '2030 年 CBAM 因子 51.5%', 'CBAM_2030', 5, 1
  UNION ALL SELECT 'CBAM_FACTOR_YEAR', '2031 年 CBAM 因子 39.0%', 'CBAM_2031', 6, 1
  UNION ALL SELECT 'CBAM_FACTOR_YEAR', '2032 年 CBAM 因子 26.5%', 'CBAM_2032', 7, 1
  UNION ALL SELECT 'CBAM_FACTOR_YEAR', '2033 年 CBAM 因子 14.0%', 'CBAM_2033', 8, 1
  UNION ALL SELECT 'CBAM_FACTOR_YEAR', '2034 年 CBAM 因子 0%', 'CBAM_2034', 9, 1
) `v`
LEFT JOIN `sys_dict_item` `i`
  ON `i`.`dict_code` = `v`.`dict_code`
 AND `i`.`item_value` = `v`.`item_value`
WHERE `i`.`id` IS NULL;

INSERT IGNORE INTO `sys_config` (`config_key`, `config_value`, `config_desc`, `is_secret`)
VALUES ('cbam.eua.price', '87.27', 'EUA 参考价（EUR/t，2026-11-19）', 0);
