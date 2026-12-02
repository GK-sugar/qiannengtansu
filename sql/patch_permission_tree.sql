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
