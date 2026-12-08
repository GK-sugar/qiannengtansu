-- ============================================================================
-- Flyway Migration: V53__energy_benchmark_standard_fix
-- 目的: 校正能效对标 9 条种子的标准号与限额值（全部按现行标准 3 级限定值）
--
-- 核对口径（2026-12，全国标准信息公共服务平台 / 国家标准全文公开系统）：
--   煤炭（井工/露天） GB 29445-2025  3级：井工 10.8、露天 8.0 kgce/t
--   焦炭（顶装）      GB 21342-2025  3级：135 kgce/t（捣固为 140）
--   电解铝           GB 21346-2022  3级：铝液交流电耗 13350 kWh/t
--   粗钢（转炉工序）  GB 21256-2025  3级：-10 kgce/t（负值：回收能源大于消耗）
--   水泥熟料         GB 16780-2021  3级：117 kgce/t
--   火力发电         GB 21258-2024  3级：600MW 超超临界 291 gce/kWh
--   磷酸二铵         GB 21344-2023  3级：传统法粒状 275 kgce/t
--   NCM 前驱体无现行国标/贵州地标（工信部行业标准仍报批），删除该基准
--
-- upper_* 为平台按基准值劣化方向生成的对标阈值（非国标分档）；
-- 转炉工序为负值指标，按 -10 / -5 / 0 递增（越差越大），避免乘负数导致方向反转。
-- ============================================================================

-- 1) 煤炭井工开采
UPDATE `energy_benchmark`
SET `standard_code` = 'GB 29445-2025',
    `benchmark_value` = 10.8,
    `upper_alert` = 10.8,
    `upper_warning` = 12.96,
    `upper_blacklist` = 16.2,
    `source` = '全国标准信息公共服务平台'
WHERE `industry` = 'COAL_MINING' AND `product` IS NULL AND `metric` = '吨原煤生产综合能耗';

-- 2) 煤炭露天开采（原“商品煤/吨煤炭生产综合能耗”行；原引标准与煤炭无关）
UPDATE `energy_benchmark`
SET `product_name` = '原煤（露天开采）',
    `metric` = '吨原煤生产综合能耗',
    `standard_code` = 'GB 29445-2025',
    `benchmark_value` = 8.0,
    `upper_alert` = 8.0,
    `upper_warning` = 9.6,
    `upper_blacklist` = 12.0,
    `source` = '全国标准信息公共服务平台'
WHERE `industry` = 'COAL_MINING' AND `product` = 'RAW_COAL' AND `metric` = '吨煤炭生产综合能耗';

-- 3) 焦炭（顶装焦炉）
UPDATE `energy_benchmark`
SET `standard_code` = 'GB 21342-2025',
    `benchmark_value` = 135.0,
    `upper_alert` = 135.0,
    `upper_warning` = 162.0,
    `upper_blacklist` = 202.5,
    `source` = '全国标准信息公共服务平台'
WHERE `industry` = 'COKING' AND `product` = 'COKE' AND `metric` = '吨焦炭生产综合能耗';

-- 4) 电解铝：指标改为标准口径“铝液交流电耗”（kWh/t）
UPDATE `energy_benchmark`
SET `metric` = '铝液交流电耗',
    `unit` = 'kWh/t',
    `standard_code` = 'GB 21346-2022',
    `benchmark_value` = 13350.0,
    `upper_alert` = 13350.0,
    `upper_warning` = 16020.0,
    `upper_blacklist` = 20025.0,
    `source` = '全国标准信息公共服务平台'
WHERE `industry` = 'ALUMINUM' AND `product` = 'ALUMINUM_INGOT' AND `metric` = '吨铝锭综合能耗';

-- 5) 粗钢：指标改为标准口径“转炉工序单位产品能耗”（负值指标）
UPDATE `energy_benchmark`
SET `metric` = '转炉工序单位产品能耗',
    `standard_code` = 'GB 21256-2025',
    `benchmark_value` = -10.0,
    `upper_alert` = -10.0,
    `upper_warning` = -5.0,
    `upper_blacklist` = 0.0,
    `source` = '全国标准信息公共服务平台'
WHERE `industry` = 'STEEL' AND `product` = 'SPECIAL_STEEL' AND `metric` = '吨钢综合能耗';

-- 6) 水泥熟料
UPDATE `energy_benchmark`
SET `standard_code` = 'GB 16780-2021',
    `benchmark_value` = 117.0,
    `upper_alert` = 117.0,
    `upper_warning` = 140.4,
    `upper_blacklist` = 175.5,
    `source` = '全国标准信息公共服务平台'
WHERE `industry` = 'CEMENT' AND `product` = 'CEMENT_PO' AND `metric` = '水泥熟料综合能耗';

-- 7) 火力发电（600MW 超超临界机组）
UPDATE `energy_benchmark`
SET `standard_code` = 'GB 21258-2024',
    `benchmark_value` = 291.0,
    `upper_alert` = 291.0,
    `upper_warning` = 349.2,
    `upper_blacklist` = 436.5,
    `source` = '全国标准信息公共服务平台'
WHERE `industry` = 'POWER' AND `product` IS NULL AND `metric` = '供电标准煤耗';

-- 8) 磷酸二铵（传统法粒状）
UPDATE `energy_benchmark`
SET `standard_code` = 'GB 21344-2023',
    `benchmark_value` = 275.0,
    `upper_alert` = 275.0,
    `upper_warning` = 330.0,
    `upper_blacklist` = 412.5,
    `source` = '全国标准信息公共服务平台'
WHERE `industry` = 'PHOS_CHEM' AND `product` = 'DAP' AND `metric` = '吨 DAP 综合能耗';

-- 9) 三元前驱体：无现行有效标准，删除基准（V2 的 PRODUCT_CATEGORY 字典保留）
DELETE FROM `energy_benchmark`
WHERE `industry` = 'NEW_MATERIAL' AND `product` = 'NCM_PRECURSOR';
