-- ============================================================================
-- Flyway Migration: V4__fill_empty_tables (合并 3 个 patch)
-- 1) patch_fill_empty_tables    —— 物流追踪 + 大屏快照
-- 2) patch_permission_tree     —— sys_permission 菜单树
-- 3) patch_role_permission     —— sys_role_permission 角色-权限绑定
-- Flyway placeholders: user=${flyway:user}, db=${flyway:database}
-- ============================================================================


-- ============================================================================
-- 补齐 qnct 空表：ent_logistics_trip / gov_summary_snapshot / sys_permission / sys_role_permission
-- 直接在 qnct 库执行；已参考 sc_material_flow(80) / ent_product(19) / sys_org(16 企业)
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1) 物流追踪 ent_logistics_trip：公路 / 铁路 / 水运 三种方式，起点省内企业、终点出口口岸或省内目的地
-- ----------------------------------------------------------------------------
INSERT INTO `ent_logistics_trip` (`trip_no`,`org_id`,`sc_flow_id`,`plate_no`,`transport_mode`,
  `start_name`,`start_lng`,`start_lat`,`end_name`,`end_lng`,`end_lat`,
  `mileage_km`,`status`,`start_time`,`arrive_time`) VALUES
  ('WL-2026-1128-001', 1001, 1, '贵B·88123', 'ROAD',
   '六盘水市盘州市红果经济开发区', 104.6480000, 25.6320000, '贵阳市观山湖区', 106.6300000, 26.6470000,
   320.500, 'ARRIVED', '2026-11-28 06:30:00', '2026-11-28 14:15:00'),
  ('WL-2026-1128-002', 1001, 2, '贵B·66541', 'ROAD',
   '六盘水市钟山区凉都大道', 104.8330000, 26.5940000, '重庆渝北区果园港', 106.6280000, 29.7150000,
   380.000, 'ARRIVED', '2026-11-27 22:00:00', '2026-11-28 08:30:00'),
  ('WL-2026-1129-001', 1002, 3, '贵D·22334', 'ROAD',
   '铜仁市大龙经济开发区', 109.2340000, 27.7280000, '贵阳市龙洞堡航空港', 106.7900000, 26.5700000,
   330.000, 'ARRIVED', '2026-11-29 07:00:00', '2026-11-29 15:00:00'),
  ('WL-2026-1129-002', 1002, 4, '贵D·77890', 'ROAD',
   '铜仁市大龙经济开发区', 109.2340000, 27.7280000, '长沙黄花综合保税区', 113.2300000, 28.1930000,
   420.000, 'IN_TRANSIT', '2026-11-29 20:00:00', NULL),
  ('WL-2026-1130-001', 1003, 5, '贵A·55678', 'RAIL',
   '贵阳市南明区', 106.7130000, 26.5700000, '成都青白江铁路港', 104.2470000, 30.6840000,
   980.000, 'IN_TRANSIT', '2026-11-30 02:30:00', NULL),
  ('WL-2026-1130-002', 1003, 6, NULL, 'RAIL',
   '贵阳市南明区', 106.7130000, 26.5700000, '深圳盐田港', 114.2860000, 22.5620000,
   1500.000, 'ARRIVED', '2026-11-28 08:00:00', '2026-11-30 18:20:00'),
  ('WL-2026-1130-003', 1004, 7, '贵A·99001', 'ROAD',
   '贵阳市清镇市站街镇', 106.4150000, 26.7250000, '佛山市三水区', 112.9040000, 23.3850000,
   1350.000, 'IN_TRANSIT', '2026-11-30 10:00:00', NULL),
  ('WL-2026-1130-004', 1005, 8, '贵A·12345', 'ROAD',
   '贵阳市修文县扎佐镇', 106.5950000, 26.8460000, '上海洋山港', 121.9530000, 30.7280000,
   1980.000, 'IN_TRANSIT', '2026-11-30 08:00:00', NULL),
  ('WL-2026-1127-001', 1006, 9, '贵B·33445', 'ROAD',
   '六盘水市水城区双水工业园', 104.9420000, 26.5910000, '贵阳市花溪区', 106.6750000, 26.4570000,
   290.000, 'ARRIVED', '2026-11-27 06:00:00', '2026-11-27 13:30:00'),
  ('WL-2026-1127-002', 1007, 10, '贵B·81111', 'ROAD',
   '六盘水市盘州市洒基镇', 104.5720000, 25.6020000, '贵阳市观山湖区', 106.6300000, 26.6470000,
   335.000, 'ARRIVED', '2026-11-27 04:30:00', '2026-11-27 12:00:00'),
  ('WL-2026-1126-001', 1008, 11, '贵F·66778', 'ROAD',
   '毕节市织金县经济开发区', 105.7650000, 26.6670000, '贵阳市云岩区', 106.7180000, 26.6140000,
   250.000, 'ARRIVED', '2026-11-26 07:00:00', '2026-11-26 12:30:00'),
  ('WL-2026-1125-001', 1010, 12, '贵A·22889', 'ROAD',
   '贵阳市白云区沙文科技园', 106.6200000, 26.7200000, '广州黄埔港', 113.4360000, 23.1090000,
   1420.000, 'IN_TRANSIT', '2026-11-29 06:00:00', NULL),
  ('WL-2026-1125-002', 1011, 13, '贵C·33990', 'ROAD',
   '遵义市播州区南白镇', 106.8250000, 27.5350000, '重庆果园港', 106.6280000, 29.7150000,
   260.000, 'ARRIVED', '2026-11-25 08:00:00', '2026-11-25 13:00:00'),
  ('WL-2026-1124-001', 1013, 14, '贵A·77112', 'ROAD',
   '贵阳市开阳县城关镇', 106.9500000, 27.0600000, '南宁市', 108.3600000, 22.8240000,
   760.000, 'ARRIVED', '2026-11-24 20:00:00', '2026-11-25 10:00:00'),
  ('WL-2026-1123-001', 1001, 15, '贵B·44556', 'ROAD',
   '六盘水市盘州市红果经济开发区', 104.6480000, 25.6320000, '广西防城港', 108.3540000, 21.6920000,
   1200.000, 'ARRIVED', '2026-11-23 06:00:00', '2026-11-24 20:00:00');

-- ----------------------------------------------------------------------------
-- 2) 大屏态势快照 gov_summary_snapshot：省→9 市州排放 / 行业排名 / 产品排名 / 月度趋势
-- ----------------------------------------------------------------------------
INSERT INTO `gov_summary_snapshot` (`snapshot_type`,`period`,`dim_key`,`co2e_total`,`org_count`,`intensity_avg`,`extra_json`) VALUES
  -- 市州排放快照（2026-Q3）
  ('REGION_CITY', '2026-Q3', '贵阳市', 12580.620000, 28, 1.856000, '{"industry_top":"磷化"}'),
  ('REGION_CITY', '2026-Q3', '六盘水市', 28640.180000, 15, 2.104000, '{"industry_top":"煤炭"}'),
  ('REGION_CITY', '2026-Q3', '遵义市', 9860.330000, 18, 1.532000, '{"industry_top":"铝冶炼"}'),
  ('REGION_CITY', '2026-Q3', '安顺市', 4280.770000, 9, 1.286000, '{"industry_top":"铝冶炼"}'),
  ('REGION_CITY', '2026-Q3', '毕节市', 6240.120000, 12, 1.742000, '{"industry_top":"化工新材料"}'),
  ('REGION_CITY', '2026-Q3', '铜仁市', 3620.450000, 8, 1.108000, '{"industry_top":"新能源材料"}'),
  ('REGION_CITY', '2026-Q3', '黔东南州', 2180.920000, 6, 0.980000, '{"industry_top":"电力"}'),
  ('REGION_CITY', '2026-Q3', '黔南州', 1960.340000, 5, 0.915000, '{"industry_top":"水泥"}'),
  ('REGION_CITY', '2026-Q3', '黔西南州', 1420.560000, 4, 0.842000, '{"industry_top":"煤炭"}'),
  -- 行业排放排名（2026-Q3）
  ('INDUSTRY', '2026-Q3', '煤炭开采和洗选业', 31260.880000, 6, 2.380000, '{"trend":"-5.2%"}'),
  ('INDUSTRY', '2026-Q3', '铝冶炼', 8246.550000, 4, 1.720000, '{"trend":"-3.1%"}'),
  ('INDUSTRY', '2026-Q3', '磷化工业', 7320.410000, 3, 1.950000, '{"trend":"-2.0%"}'),
  ('INDUSTRY', '2026-Q3', '水泥制造', 5820.300000, 4, 1.480000, '{"trend":"+1.2%"}'),
  ('INDUSTRY', '2026-Q3', '火力发电', 4980.620000, 2, 2.120000, '{"trend":"-8.5%"}'),
  ('INDUSTRY', '2026-Q3', '钢压延加工', 3240.120000, 2, 1.360000, '{"trend":"+0.8%"}'),
  ('INDUSTRY', '2026-Q3', '新能源材料制造', 2860.940000, 2, 0.920000, '{"trend":"-6.3%"}'),
  ('INDUSTRY', '2026-Q3', '化工新材料', 1960.500000, 3, 1.560000, '{"trend":"-1.5%"}'),
  ('INDUSTRY', '2026-Q3', '焦炭制造', 1420.770000, 1, 2.880000, '{"trend":"-12.4%"}'),
  -- 产品碳强度排名（2026-Q3）
  ('PRODUCT', '2026-Q3', '原铝锭', 7246.000000, 4, 12.460000, '{"unit":"t/t"}'),
  ('PRODUCT', '2026-Q3', '粗钢', 4820.000000, 2, 3.560000, '{"unit":"t/t"}'),
  ('PRODUCT', '2026-Q3', '精煤（洗选产品）', 3842.750000, 6, 0.184200, '{"unit":"t/MJ"}'),
  ('PRODUCT', '2026-Q3', '磷酸二铵', 3620.500000, 2, 0.940000, '{"unit":"t/t"}'),
  ('PRODUCT', '2026-Q3', '水泥', 2180.300000, 4, 0.580000, '{"unit":"t/t"}'),
  ('PRODUCT', '2026-Q3', '三元前驱体', 1286.400000, 2, 1.208000, '{"unit":"t/t"}'),
  ('PRODUCT', '2026-Q3', '上网电量', 820.440000, 2, 0.520000, '{"unit":"kg/kWh"}'),
  -- 月度趋势（2026 年 6 月~11 月）
  ('TREND', '2026-06', 'total_emission', 62840.500000, 30, 1.684000, '{"abnormal":3}'),
  ('TREND', '2026-07', 'total_emission', 64120.330000, 30, 1.702000, '{"abnormal":5}'),
  ('TREND', '2026-08', 'total_emission', 63048.800000, 30, 1.678000, '{"abnormal":2}'),
  ('TREND', '2026-09', 'total_emission', 61420.120000, 30, 1.642000, '{"abnormal":4}'),
  ('TREND', '2026-10', 'total_emission', 59104.660000, 30, 1.612000, '{"abnormal":1}'),
  ('TREND', '2026-11', 'total_emission', 58420.900000, 30, 1.594000, '{"abnormal":2}');


-- ============================================================================
-- sys_permission：完整菜单树（MENU + BUTTON）
-- 按前端 router/index.ts 的 43 个路由 + 按钮级权限构建
-- ============================================================================
INSERT INTO `sys_permission` (`id`,`parent_id`,`perm_type`,`perm_code`,`perm_name`,`route_path`,`component`,`icon`,`sort`,`visible`,`status`) VALUES
  -- ========== 一级：端入口 ==========
  (1,  0, 'MENU', 'enterprise',          '企业管理端',   '/enterprise',      'enterprise/Dashboard',        'OfficeBuilding', 1, 1, 'ENABLED'),
  (2,  0, 'MENU', 'gov',                '省厅监管端',   '/gov',             'gov/Dashboard',               'Monitor',         2, 1, 'ENABLED'),
  (3,  0, 'MENU', 'agency',             '核查机构端',   '/agency',          'agency/Dashboard',            'Files',           3, 1, 'ENABLED'),
  (4,  0, 'MENU', 'national',           '国家级终审端', '/national',        'national/Issuance',           'Medal',           4, 1, 'ENABLED'),
  (5,  0, 'MENU', 'admin',              '系统管理端',   '/admin',           'admin/Dashboard',             'Setting',         5, 1, 'ENABLED'),

  -- ========== 企业端 ==========
  (101, 1, 'MENU', 'ent:dashboard',       '数据看板',     '/enterprise/dashboard',       'enterprise/dashboard/index',     'DataBoard',     1, 1, 'ENABLED'),
  (102, 1, 'MENU', 'ent:data-entry',      '碳数据填报',   '/enterprise/data-entry',      'enterprise/data-entry/index',    'Document',      2, 1, 'ENABLED'),
  (103, 1, 'MENU', 'ent:lab-report',      '化验单识别',   '/enterprise/lab-report',      'enterprise/lab-report/index',    'Picture',       3, 1, 'ENABLED'),
  (104, 1, 'MENU', 'ent:calc-report',     '碳排核算与报告','/enterprise/calc-report',     'enterprise/calc-report/index',   'EditPen',       4, 1, 'ENABLED'),
  (105, 1, 'MENU', 'ent:rectify',         '整改计划与预算','/enterprise/rectify',         'enterprise/rectify/index',       'Warning',       5, 1, 'ENABLED'),
  (106, 1, 'MENU', 'ent:vam',             '瓦斯与合规',   '/enterprise/vam',             'enterprise/vam/index',           'Mountain',      6, 1, 'ENABLED'),
  (107, 1, 'MENU', 'ent:carbon-account',  '碳账户与履约', '/enterprise/carbon-account',  'enterprise/carbon-account/index','Wallet',        7, 1, 'ENABLED'),
  (108, 1, 'MENU', 'ent:footprint',       '产品碳足迹',   '/enterprise/footprint',       'enterprise/footprint/index',     'Aim',           8, 1, 'ENABLED'),
  (109, 1, 'MENU', 'ent:cbam',            'CBAM 申报',    '/enterprise/cbam',            'enterprise/cbam/index',          'Money',         9, 1, 'ENABLED'),
  (110, 1, 'MENU', 'ent:ai',              'AI 碳管家',    '/enterprise/ai',              'enterprise/ai/index',            'ChatDotRound',  10,1, 'ENABLED'),
  (111, 1, 'MENU', 'ent:passport',        '护照申请',     '/enterprise/passport',        'enterprise/passport/index',      'Tickets',       11,1, 'ENABLED'),
  (112, 1, 'MENU', 'ent:supply',          '供应链协同',   '/enterprise/supply',          'enterprise/supply/index',        'Connection',    12,1, 'ENABLED'),
  (113, 1, 'MENU', 'ent:logistics',       '物流追踪',     '/enterprise/logistics',       'enterprise/logistics/index',     'Van',           13,1, 'ENABLED'),
  (114, 1, 'MENU', 'ent:finance',         '绿色金融',     '/enterprise/finance',         'enterprise/finance/index',       'Coin',          14,1, 'ENABLED'),
  (115, 1, 'MENU', 'ent:export',          '出海数据包',   '/enterprise/export',          'enterprise/export/index',        'Download',      15,1, 'ENABLED'),

  -- 企业端按钮级
  (1001,104,'BUTTON','ent:report:run',     '运行核算',    NULL, NULL, NULL, 1, 1, 'ENABLED'),
  (1002,104,'BUTTON','ent:report:export',  '下载报告',    NULL, NULL, NULL, 2, 1, 'ENABLED'),
  (1003,105,'BUTTON','ent:rectify:submit', '提交整改',    NULL, NULL, NULL, 1, 1, 'ENABLED'),
  (1004,111,'BUTTON','ent:passport:create','新建护照',    NULL, NULL, NULL, 1, 1, 'ENABLED'),
  (1005,115,'BUTTON','ent:export:generate','生成数据包',  NULL, NULL, NULL, 1, 1, 'ENABLED'),

  -- ========== 省厅监管端 ==========
  (201, 2, 'MENU', 'gov:dashboard',       '监管工作台',       '/gov/dashboard',        'gov/dashboard/index',        'DataBoard',   1,1,'ENABLED'),
  (202, 2, 'MENU', 'gov:review',          '智能初审台',       '/gov/review',           'gov/review/index',           'Document',    2,1,'ENABLED'),
  (203, 2, 'MENU', 'gov:register',        '注册审批',         '/gov/register',         'gov/register/index',         'User',        3,1,'ENABLED'),
  (204, 2, 'MENU', 'gov:dispatch',        '核查派单',         '/gov/dispatch',         'gov/dispatch/index',         'Promotion',   4,1,'ENABLED'),
  (205, 2, 'MENU', 'gov:verification',    '核查工作台',       '/gov/verification',     'gov/verification/index',     'Reading',     5,1,'ENABLED'),
  (206, 2, 'MENU', 'gov:factors',         '因子库管理',       '/gov/factors',          'gov/factors/index',          'Collection',  6,1,'ENABLED'),
  (207, 2, 'MENU', 'gov:seal',            '意见书回传',       '/gov/seal',             'gov/seal/index',             'Stamp',       7,1,'ENABLED'),
  (208, 2, 'MENU', 'gov:big-screen',      '态势感知大屏',     '/gov/big-screen',       'gov/big-screen/index',       'Monitor',     8,1,'ENABLED'),

  -- 省厅按钮级
  (2001,202,'BUTTON','gov:review:approve','初审通过',  NULL, NULL, NULL, 1,1,'ENABLED'),
  (2002,202,'BUTTON','gov:review:reject', '初审退回',  NULL, NULL, NULL, 2,1,'ENABLED'),
  (2003,203,'BUTTON','gov:register:approve','审批通过',NULL, NULL, NULL, 1,1,'ENABLED'),
  (2004,203,'BUTTON','gov:register:reject','审批驳回', NULL, NULL, NULL, 2,1,'ENABLED'),
  (2005,204,'BUTTON','gov:dispatch:assign','派发任务', NULL, NULL, NULL, 1,1,'ENABLED'),
  (2006,206,'BUTTON','gov:factors:save',   '保存因子',  NULL, NULL, NULL, 1,1,'ENABLED'),
  (2007,206,'BUTTON','gov:factors:activate','激活版本',NULL, NULL, NULL, 2,1,'ENABLED'),
  (2008,206,'BUTTON','gov:factors:rollback','回滚版本',NULL, NULL, NULL, 3,1,'ENABLED'),

  -- ========== 核查机构端 ==========
  (301, 3, 'MENU', 'agency:dashboard',    '数据包接收',   '/agency/dashboard', 'agency/dashboard/index',  'Files',       1,1,'ENABLED'),
  (302, 3, 'MENU', 'agency:review',       '国际标准复核', '/agency/review',    'agency/review/index',     'Reading',     2,1,'ENABLED'),
  (303, 3, 'MENU', 'agency:passport',     '护照签发',     '/agency/passport',  'agency/passport/index',   'Tickets',     3,1,'ENABLED'),

  -- ========== 国家级终审端 ==========
  (401, 4, 'MENU', 'national:issuance',   '终审与发证中心','/national/issuance','national/issuance/index',  'Medal',      1,1,'ENABLED'),
  (402, 4, 'MENU', 'national:register',  '注册终审',      '/national/register', 'national/register/index', 'User',       2,1,'ENABLED'),
  (403, 4, 'MENU', 'national:monitor',    '跨国互认监控',  '/national/monitor',  'national/monitor/index',  'View',       3,1,'ENABLED'),
  (404, 4, 'MENU', 'national:forecast',   '宏观预测驾驶舱','/national/forecast', 'national/forecast/index', 'TrendCharts',4,1,'ENABLED'),
  (405, 4, 'MENU', 'national:tariff',     '国际关税预警',  '/national/tariff',   'national/tariff/index',   'Money',      5,1,'ENABLED'),
  (406, 4, 'MENU', 'national:blacklist', '黑名单通报系统','/national/blacklist','national/blacklist/index','Warning',    6,1,'ENABLED'),

  -- ========== 系统管理端 ==========
  (501, 5, 'MENU', 'admin:dashboard',    '系统监控看板',       '/admin/dashboard',    'admin/dashboard/index',    'DataBoard', 1,1,'ENABLED'),
  (502, 5, 'MENU', 'admin:rbac',          'RBAC 权限控制中心',  '/admin/rbac',         'admin/rbac/index',         'Key',        2,1,'ENABLED'),
  (503, 5, 'MENU', 'admin:audit-center',  '全链路操作审计中心', '/admin/audit-center',  'admin/audit-center/index', 'DocumentChecked',3,1,'ENABLED'),
  (504, 5, 'MENU', 'admin:dict',          '数据字典与基础配置', '/admin/dict',         'admin/dict/index',         'Setting',    4,1,'ENABLED'),
  (505, 5, 'MENU', 'admin:monitor',       '系统运行与接口监控', '/admin/monitor',      'admin/monitor/index',      'Monitor',    5,1,'ENABLED');


-- ============================================================================
-- sys_role_permission：按角色绑定菜单/按钮权限
-- role_id 参照 base-data.sql sys_role：
--   1=SUPER_ADMIN(全部)  2=GOV_ADMIN(省厅)  3=GOV_REVIEWER  4=GOV_INSPECTOR
--   5=AGENCY_REVIEWER(核查)  6=ENT_ADMIN  7=ENT_USER(企业精简)  8=NATIONAL_REVIEWER
-- ============================================================================

-- SUPER_ADMIN(1)：端入口全部 + 全部菜单 + 全部按钮
INSERT INTO `sys_role_permission` (`role_id`,`permission_id`) VALUES
  -- 全部 5 个端入口
  (1,1),(1,2),(1,3),(1,4),(1,5),
  -- 企业端菜单 101~115
  (1,101),(1,102),(1,103),(1,104),(1,105),(1,106),(1,107),(1,108),(1,109),(1,110),(1,111),(1,112),(1,113),(1,114),(1,115),
  -- 企业端按钮 1001~1005
  (1,1001),(1,1002),(1,1003),(1,1004),(1,1005),
  -- 省厅菜单 201~208
  (1,201),(1,202),(1,203),(1,204),(1,205),(1,206),(1,207),(1,208),
  -- 省厅按钮 2001~2008
  (1,2001),(1,2002),(1,2003),(1,2004),(1,2005),(1,2006),(1,2007),(1,2008),
  -- 核查端 301~303
  (1,301),(1,302),(1,303),
  -- 国家级 401~406
  (1,401),(1,402),(1,403),(1,404),(1,405),(1,406),
  -- 系统端 501~505
  (1,501),(1,502),(1,503),(1,504),(1,505);

-- GOV_ADMIN(2)：省厅端全部 + 国家级入口（跨端终审可见）
INSERT INTO `sys_role_permission` (`role_id`,`permission_id`) VALUES
  (2,2),
  (2,201),(2,202),(2,203),(2,204),(2,205),(2,206),(2,207),(2,208),
  (2,2001),(2,2002),(2,2003),(2,2004),(2,2005),(2,2006),(2,2007),(2,2008),
  (2,1);

-- GOV_REVIEWER(3)：初审 + 注册审批通过
INSERT INTO `sys_role_permission` (`role_id`,`permission_id`) VALUES
  (3,2),
  (3,201),(3,202),(3,203),
  (3,2001),(3,2002),(3,2003);

-- GOV_INSPECTOR(4)：派单 + 核查工作台
INSERT INTO `sys_role_permission` (`role_id`,`permission_id`) VALUES
  (4,2),
  (4,201),(4,204),(4,205),
  (4,2005);

-- AGENCY_REVIEWER(5)：核查机构端全部
INSERT INTO `sys_role_permission` (`role_id`,`permission_id`) VALUES
  (5,3),
  (5,301),(5,302),(5,303);

-- ENT_ADMIN(6)：企业端全部
INSERT INTO `sys_role_permission` (`role_id`,`permission_id`) VALUES
  (6,1),
  (6,101),(6,102),(6,103),(6,104),(6,105),(6,106),(6,107),(6,108),(6,109),(6,110),(6,111),(6,112),(6,113),(6,114),(6,115),
  (6,1001),(6,1002),(6,1003),(6,1004),(6,1005);

-- ENT_USER(7)：企业精简（看板 + 填报 + 核算 + 护照查看）
INSERT INTO `sys_role_permission` (`role_id`,`permission_id`) VALUES
  (7,1),
  (7,101),(7,102),(7,104),(7,108),(7,110),(7,111),
  (7,1001),(7,1002);

-- NATIONAL_REVIEWER(8)：国家级终审端全部
INSERT INTO `sys_role_permission` (`role_id`,`permission_id`) VALUES
  (8,4),
  (8,401),(8,402),(8,403),(8,404),(8,405),(8,406),
  (8,2003);
