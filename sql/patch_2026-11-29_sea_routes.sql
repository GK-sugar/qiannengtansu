-- ============================================================================
-- 黔能碳溯 · 国际物流真实航路修正（2026-11-29）
-- 问题：跨国运单只有起终点两点，地图呈“直线运”，不符合真实海运航线。
-- 处理：为国际海运补齐真实航路节点，并修正里程（按航路约算）。
-- 幂等：可重复执行。
-- ============================================================================

-- ---------- 欧洲线（汉堡）：马六甲 → 印度洋 → 亚丁湾 → 苏伊士 → 地中海 → 直布罗陀 → 大西洋 ----------
UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '马六甲海峡', 'lng', 103.80, 'lat', 1.35),
      JSON_OBJECT('name', '印度洋', 'lng', 78.00, 'lat', 6.00),
      JSON_OBJECT('name', '亚丁湾', 'lng', 49.00, 'lat', 12.20),
      JSON_OBJECT('name', '苏伊士运河', 'lng', 32.55, 'lat', 29.93),
      JSON_OBJECT('name', '地中海', 'lng', 18.00, 'lat', 36.00),
      JSON_OBJECT('name', '直布罗陀海峡', 'lng', -5.60, 'lat', 36.00),
      JSON_OBJECT('name', '大西洋', 'lng', -9.00, 'lat', 44.00),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    ),
    mileage_km = CASE
      WHEN start_name LIKE '%上海%' THEN 15800
      WHEN start_name LIKE '%深圳%' THEN 16500
      ELSE 17000 END
WHERE deleted = 0 AND end_name LIKE '%汉堡港%';

-- ---------- 鹿特丹 / 安特卫普：苏伊士 → 直布罗陀 → 英吉利海峡 ----------
UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '马六甲海峡', 'lng', 103.80, 'lat', 1.35),
      JSON_OBJECT('name', '印度洋', 'lng', 78.00, 'lat', 6.00),
      JSON_OBJECT('name', '亚丁湾', 'lng', 49.00, 'lat', 12.20),
      JSON_OBJECT('name', '苏伊士运河', 'lng', 32.55, 'lat', 29.93),
      JSON_OBJECT('name', '地中海', 'lng', 18.00, 'lat', 36.00),
      JSON_OBJECT('name', '直布罗陀海峡', 'lng', -5.60, 'lat', 36.00),
      JSON_OBJECT('name', '英吉利海峡', 'lng', -1.50, 'lat', 49.50),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    ),
    mileage_km = CASE
      WHEN start_name LIKE '%上海%' THEN 15600
      WHEN start_name LIKE '%深圳%' THEN 16300
      ELSE 16800 END
WHERE deleted = 0 AND (end_name LIKE '%鹿特丹港%' OR end_name LIKE '%安特卫普%');

-- ---------- 热那亚：苏伊士 → 地中海 ----------
UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '马六甲海峡', 'lng', 103.80, 'lat', 1.35),
      JSON_OBJECT('name', '印度洋', 'lng', 78.00, 'lat', 6.00),
      JSON_OBJECT('name', '亚丁湾', 'lng', 49.00, 'lat', 12.20),
      JSON_OBJECT('name', '苏伊士运河', 'lng', 32.55, 'lat', 29.93),
      JSON_OBJECT('name', '地中海', 'lng', 18.00, 'lat', 36.00),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    ),
    mileage_km = 14500
WHERE deleted = 0 AND end_name LIKE '%热那亚港%';

-- ---------- 中东线（杰贝阿里）：马六甲 → 印度洋 → 霍尔木兹 ----------
UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '马六甲海峡', 'lng', 103.80, 'lat', 1.35),
      JSON_OBJECT('name', '印度洋', 'lng', 72.00, 'lat', 10.00),
      JSON_OBJECT('name', '霍尔木兹海峡', 'lng', 56.50, 'lat', 26.50),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    ),
    mileage_km = CASE WHEN start_name LIKE '%深圳%' THEN 9800 ELSE 9500 END
WHERE deleted = 0 AND end_name LIKE '%杰贝阿里港%';

-- ---------- 美洲线（洛杉矶/长滩）：巴士海峡 → 北太平洋 ----------
UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '巴士海峡', 'lng', 121.50, 'lat', 20.50),
      JSON_OBJECT('name', '北太平洋', 'lng', 170.00, 'lat', 35.00),
      JSON_OBJECT('name', '东太平洋', 'lng', -150.00, 'lat', 42.00),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    ),
    mileage_km = CASE WHEN end_name LIKE '%长滩%' THEN 11500 ELSE 11600 END
WHERE deleted = 0 AND (end_name LIKE '%洛杉矶港%' OR end_name LIKE '%长滩港%');

-- ---------- 澳洲线（墨尔本）：望加锡 → 帝汶海 → 澳西 ----------
UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '望加锡海峡', 'lng', 117.00, 'lat', -2.00),
      JSON_OBJECT('name', '帝汶海', 'lng', 126.00, 'lat', -11.00),
      JSON_OBJECT('name', '澳大利亚西海岸', 'lng', 114.00, 'lat', -30.00),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    ),
    mileage_km = 9100
WHERE deleted = 0 AND end_name LIKE '%墨尔本港%';

-- ---------- 东北亚线（釜山）：东海沿岸 ----------
UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '东海', 'lng', 124.00, 'lat', 30.00),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    ),
    mileage_km = CASE WHEN start_name LIKE '%深圳%' THEN 2400 ELSE 2300 END
WHERE deleted = 0 AND end_name LIKE '%釜山港%';

-- ---------- 东南亚线（新加坡）：南海 ----------
UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '南海', 'lng', 110.00, 'lat', 10.00),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    ),
    mileage_km = 2600
WHERE deleted = 0 AND end_name LIKE '%新加坡裕廊港%';

-- ---------- 国内铁路/公路长途：补中途枢纽 ----------
UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '南宁', 'lng', 108.32, 'lat', 22.82),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    )
WHERE deleted = 0 AND end_name LIKE '%防城港%' AND start_name NOT LIKE '%防城港%'
  AND JSON_LENGTH(route_json) <= 2;

UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '广州', 'lng', 113.26, 'lat', 23.13),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    )
WHERE deleted = 0 AND (end_name LIKE '%深圳盐田港%' OR end_name LIKE '%深圳蛇口港%')
  AND start_name NOT LIKE '%深圳%' AND JSON_LENGTH(route_json) <= 2;

UPDATE ent_logistics_trip
SET route_json = JSON_ARRAY(
      JSON_OBJECT('name', start_name, 'lng', start_lng, 'lat', start_lat),
      JSON_OBJECT('name', '长沙', 'lng', 112.94, 'lat', 28.23),
      JSON_OBJECT('name', '南昌', 'lng', 115.86, 'lat', 28.68),
      JSON_OBJECT('name', '杭州', 'lng', 120.16, 'lat', 30.27),
      JSON_OBJECT('name', end_name, 'lng', end_lng, 'lat', end_lat)
    )
WHERE deleted = 0 AND end_name LIKE '%上海洋山港%' AND JSON_LENGTH(route_json) <= 2;

SELECT 'sea routes applied' AS result;
