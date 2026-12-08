-- V52：超管端「绿色金融审批」菜单与接口权限
-- 背景：/admin/finance 页面已在路由与 menus.ts 中存在，后端 /api/v1/admin/finance/** 也已实现，
-- 但 V25 只补了 admin:api-key，缺少绿色金融菜单与接口权限，导致 superadmin 登录后 menuPaths
-- 不含该路由，侧边栏不可见且被路由守卫重定向。不要改 V25（会破坏已执行库的 checksum）。

-- 1) 菜单权限：id=507（V4 超管菜单 501-505、V25 新增 506 之后的下一个空位）
INSERT IGNORE INTO sys_permission
  (id,parent_id,perm_type,perm_code,perm_name,route_path,component,icon,sort,visible,status,create_time,update_time,deleted)
VALUES
  (507,5,'MENU','admin:finance','绿色金融审批','/admin/finance','admin/finance/index','Medal',507,1,'ENABLED',NOW(),NOW(),0);

-- 2) 接口权限：id=3506，parent 指向新菜单（V25 超管接口 3501-3505 之后）
INSERT IGNORE INTO sys_permission
  (id,parent_id,perm_type,perm_code,perm_name,route_path,component,icon,sort,visible,status,create_time,update_time,deleted)
VALUES
  (3506,507,'API','api:admin:finance','绿色金融审批','/api/v1/admin/finance/**',NULL,NULL,965,0,'ENABLED',NOW(),NOW(),0);

-- 3) 授予 SUPER_ADMIN：V25 的全量授权只在当时生效，后续新增权限需显式补授
INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p
  ON p.id IN (507, 3506)
WHERE r.role_code = 'SUPER_ADMIN' AND r.deleted = 0;
