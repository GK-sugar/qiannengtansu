-- ============================================================================
-- Flyway Migration: V25__rbac_menu_api_permissions
-- 目的: 补齐菜单权限 + 引入接口级权限（api:*），并把角色授权按现有菜单对齐
-- ============================================================================

-- 1. 补齐未纳入权限树的页面菜单
INSERT IGNORE INTO sys_permission
  (id,parent_id,perm_type,perm_code,perm_name,route_path,component,icon,sort,visible,status,create_time,update_time,deleted)
VALUES
  (116,1,'MENU','ent:scope3','企业 Scope 3 分摊','/enterprise/scope3',NULL,'PieChart',116,1,'ENABLED',NOW(),NOW(),0),
  (117,1,'MENU','ent:esg','企业 ESG 披露','/enterprise/esg',NULL,'DataAnalysis',117,1,'ENABLED',NOW(),NOW(),0),
  (118,1,'MENU','ent:evidence','企业证据链','/enterprise/evidence',NULL,'Files',118,1,'ENABLED',NOW(),NOW(),0),
  (119,1,'MENU','ent:benchmark','企业能效对标','/enterprise/benchmark',NULL,'DataLine',119,1,'ENABLED',NOW(),NOW(),0),
  (120,1,'MENU','ent:standards','企业标准与政策库','/enterprise/standards',NULL,'Reading',120,1,'ENABLED',NOW(),NOW(),0),
  (209,2,'MENU','gov:standards','省厅标准与政策库','/gov/standards',NULL,'Reading',209,1,'ENABLED',NOW(),NOW(),0),
  (304,3,'MENU','agency:benchmark','核查机构能效对标','/agency/benchmark',NULL,'DataLine',304,1,'ENABLED',NOW(),NOW(),0),
  (407,4,'MENU','national:standards','国家标准与政策库','/national/standards',NULL,'Reading',407,1,'ENABLED',NOW(),NOW(),0),
  (506,5,'MENU','admin:api-key','开放 API 管理','/admin/api-key',NULL,'Key',506,1,'ENABLED',NOW(),NOW(),0);

-- 2. 接口级权限：parent_id 指向对应菜单，便于按菜单授权自动对齐
INSERT IGNORE INTO sys_permission
  (id,parent_id,perm_type,perm_code,perm_name,route_path,component,icon,sort,visible,status,create_time,update_time,deleted)
VALUES
  -- 共享接口
  (3001,0,'API','api:auth','认证与登出','/api/v1/auth/**',NULL,NULL,900,0,'ENABLED',NOW(),NOW(),0),
  (3002,0,'API','api:files','文件上传下载','/api/v1/files/**',NULL,NULL,901,0,'ENABLED',NOW(),NOW(),0),
  (3003,0,'API','api:notify','站内通知','/api/v1/notify/**',NULL,NULL,902,0,'ENABLED',NOW(),NOW(),0),
  (3004,0,'API','api:standards','标准政策库','/api/v1/standards/**',NULL,NULL,903,0,'ENABLED',NOW(),NOW(),0),
  (3005,0,'API','api:energy','能效对标','/api/v1/energy/**',NULL,NULL,904,0,'ENABLED',NOW(),NOW(),0),
  (3006,0,'API','api:ai','AI 助手','/api/v1/ai/**',NULL,NULL,905,0,'ENABLED',NOW(),NOW(),0),
  -- 企业端
  (3101,102,'API','api:ent:energy-data','碳数据填报','/api/v1/enterprise/energy-data/**',NULL,NULL,910,0,'ENABLED',NOW(),NOW(),0),
  (3102,103,'API','api:ent:lab-report','化验单识别','/api/v1/enterprise/lab-report/**',NULL,NULL,911,0,'ENABLED',NOW(),NOW(),0),
  (3103,104,'API','api:ent:calc','碳排核算','/api/v1/enterprise/calc/**',NULL,NULL,912,0,'ENABLED',NOW(),NOW(),0),
  (3104,104,'API','api:ent:report','核算报告','/api/v1/enterprise/report/**',NULL,NULL,913,0,'ENABLED',NOW(),NOW(),0),
  (3105,105,'API','api:ent:rectify','整改计划','/api/v1/enterprise/rectify/**',NULL,NULL,914,0,'ENABLED',NOW(),NOW(),0),
  (3106,106,'API','api:ent:vam','瓦斯与合规','/api/v1/enterprise/vam/**',NULL,NULL,915,0,'ENABLED',NOW(),NOW(),0),
  (3107,107,'API','api:ent:carbon-account','碳账户与履约','/api/v1/enterprise/carbon-account/**',NULL,NULL,916,0,'ENABLED',NOW(),NOW(),0),
  (3108,108,'API','api:ent:footprint','产品碳足迹','/api/v1/enterprise/product-footprint/**',NULL,NULL,917,0,'ENABLED',NOW(),NOW(),0),
  (3109,109,'API','api:ent:cbam','CBAM 申报','/api/v1/enterprise/cbam/**',NULL,NULL,918,0,'ENABLED',NOW(),NOW(),0),
  (3110,110,'API','api:ent:ai','企业 AI 问答','/api/v1/enterprise/ai/**',NULL,NULL,919,0,'ENABLED',NOW(),NOW(),0),
  (3111,111,'API','api:ent:passport','护照申请','/api/v1/enterprise/passport/**',NULL,NULL,920,0,'ENABLED',NOW(),NOW(),0),
  (3112,112,'API','api:ent:supply','供应链协同','/api/v1/enterprise/supply/**',NULL,NULL,921,0,'ENABLED',NOW(),NOW(),0),
  (3113,113,'API','api:ent:logistics','物流追踪','/api/v1/enterprise/logistics/**',NULL,NULL,922,0,'ENABLED',NOW(),NOW(),0),
  (3114,114,'API','api:ent:finance','绿色金融','/api/v1/enterprise/finance/**',NULL,NULL,923,0,'ENABLED',NOW(),NOW(),0),
  (3115,115,'API','api:ent:package','出海数据包','/api/v1/enterprise/package/**',NULL,NULL,924,0,'ENABLED',NOW(),NOW(),0),
  (3116,118,'API','api:ent:evidence','证据链管理','/api/v1/enterprise/evidence/**',NULL,NULL,925,0,'ENABLED',NOW(),NOW(),0),
  (3117,117,'API','api:ent:esg','ESG 披露','/api/v1/enterprise/esg/**',NULL,NULL,926,0,'ENABLED',NOW(),NOW(),0),
  (3118,116,'API','api:ent:scope3','Scope 3 分摊','/api/v1/enterprise/scope3/**',NULL,NULL,927,0,'ENABLED',NOW(),NOW(),0),
  -- 省厅端
  (3201,208,'API','api:gov:screen','态势大屏','/api/v1/gov/screen/**',NULL,NULL,930,0,'ENABLED',NOW(),NOW(),0),
  (3202,202,'API','api:gov:review','智能初审','/api/v1/gov/review/**',NULL,NULL,931,0,'ENABLED',NOW(),NOW(),0),
  (3203,205,'API','api:gov:inspection','核查派单','/api/v1/gov/inspection/**',NULL,NULL,932,0,'ENABLED',NOW(),NOW(),0),
  (3204,205,'API','api:gov:checkin','移动执法打卡','/api/v1/gov/checkin/**',NULL,NULL,933,0,'ENABLED',NOW(),NOW(),0),
  (3205,206,'API','api:gov:factors','因子库管理','/api/v1/gov/factors/**',NULL,NULL,934,0,'ENABLED',NOW(),NOW(),0),
  (3206,207,'API','api:gov:seal','意见书回传','/api/v1/gov/seal/**',NULL,NULL,935,0,'ENABLED',NOW(),NOW(),0),
  (3207,205,'API','api:gov:verification','核查工作台','/api/v1/gov/verification/**',NULL,NULL,936,0,'ENABLED',NOW(),NOW(),0),
  (3208,203,'API','api:gov:register','注册审批','/api/v1/gov/register/**',NULL,NULL,937,0,'ENABLED',NOW(),NOW(),0),
  -- 核查机构端
  (3301,301,'API','api:agency:packages','数据包接收','/api/v1/agency/packages/**',NULL,NULL,940,0,'ENABLED',NOW(),NOW(),0),
  (3302,302,'API','api:agency:review','国际标准复核','/api/v1/agency/review/**',NULL,NULL,941,0,'ENABLED',NOW(),NOW(),0),
  -- 国家级端
  (3401,401,'API','api:national:issuance','终审发证','/api/v1/national/issuance/**',NULL,NULL,950,0,'ENABLED',NOW(),NOW(),0),
  (3402,402,'API','api:national:register','注册终审','/api/v1/national/register/**',NULL,NULL,951,0,'ENABLED',NOW(),NOW(),0),
  (3403,403,'API','api:national:monitor','跨国互认监控','/api/v1/national/monitor/**',NULL,NULL,952,0,'ENABLED',NOW(),NOW(),0),
  (3404,404,'API','api:national:forecast','宏观预测','/api/v1/national/forecast/**',NULL,NULL,953,0,'ENABLED',NOW(),NOW(),0),
  (3405,405,'API','api:national:tariff','关税预警','/api/v1/national/tariff/**',NULL,NULL,954,0,'ENABLED',NOW(),NOW(),0),
  (3406,406,'API','api:national:blacklist','黑名单通报','/api/v1/national/blacklist/**',NULL,NULL,955,0,'ENABLED',NOW(),NOW(),0),
  (3407,401,'API','api:national:cbam-cert','CBAM 证书','/api/v1/national/cbam/cert/**',NULL,NULL,956,0,'ENABLED',NOW(),NOW(),0),
  -- 超管端
  (3501,502,'API','api:admin:rbac','RBAC 管理','/api/v1/admin/rbac/**',NULL,NULL,960,0,'ENABLED',NOW(),NOW(),0),
  (3502,503,'API','api:admin:audit','审计存证','/api/v1/admin/audit-center/**',NULL,NULL,961,0,'ENABLED',NOW(),NOW(),0),
  (3503,504,'API','api:admin:dict','数据字典','/api/v1/admin/dict/**',NULL,NULL,962,0,'ENABLED',NOW(),NOW(),0),
  (3504,506,'API','api:admin:api-key','开放 API 管理','/api/v1/admin/api-key/**',NULL,NULL,963,0,'ENABLED',NOW(),NOW(),0),
  (3505,505,'API','api:admin:monitor','系统监控','/api/v1/admin/monitor/**',NULL,NULL,964,0,'ENABLED',NOW(),NOW(),0);

-- 3. 角色授权：补齐新增菜单
INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p
  ON p.id IN (116,117,118,119,120)
WHERE r.role_code = 'ENT_ADMIN' AND r.deleted = 0;

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, 209 FROM sys_role r
WHERE r.role_code IN ('GOV_ADMIN','GOV_REVIEWER','GOV_INSPECTOR') AND r.deleted = 0;

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, 304 FROM sys_role r
WHERE r.role_code = 'AGENCY_REVIEWER' AND r.deleted = 0;

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, 407 FROM sys_role r
WHERE r.role_code = 'NATIONAL_REVIEWER' AND r.deleted = 0;

-- 4. 角色授权：接口权限与已授予的对应菜单自动对齐
INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT DISTINCT rp.role_id, api.id
FROM sys_role_permission rp
JOIN sys_permission api
  ON api.perm_type = 'API' AND api.parent_id = rp.permission_id
 AND api.status = 'ENABLED' AND api.deleted = 0
WHERE api.id BETWEEN 3000 AND 3999;


-- 4.1 默认按“端”授予接口权限：避免仪表盘跨模块取数（如省厅首页调用 screen/review/verification）
-- 管理员可在权限树中按需细化；菜单级权限仍控制侧边栏/路由可见性。
INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p
  ON p.id BETWEEN 3101 AND 3118
WHERE r.role_code IN ('ENT_ADMIN','ENT_USER') AND r.deleted = 0;

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p
  ON p.id BETWEEN 3201 AND 3208
WHERE r.role_code IN ('GOV_ADMIN','GOV_REVIEWER','GOV_INSPECTOR') AND r.deleted = 0;

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p
  ON p.id BETWEEN 3301 AND 3302
WHERE r.role_code = 'AGENCY_REVIEWER' AND r.deleted = 0;

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p
  ON p.id BETWEEN 3401 AND 3407
WHERE r.role_code = 'NATIONAL_REVIEWER' AND r.deleted = 0;

-- 5. 共享接口授权给所有启用角色（新角色创建时也会自动补发）
INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p
  ON p.id IN (3001,3002,3003,3004,3005,3006)
WHERE r.deleted = 0 AND r.status = 'ENABLED';

-- 6. 超管拥有全部权限
INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p
  ON p.status = 'ENABLED' AND p.deleted = 0
WHERE r.role_code = 'SUPER_ADMIN' AND r.deleted = 0;
