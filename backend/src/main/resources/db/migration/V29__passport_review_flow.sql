-- V29：护照申请自动流转 + 单位注释修正
-- 1) 核查任务支持“待领取”：agency_id 允许为空，由核查机构复核时认领。
-- 2) 修正 ent_product_footprint 的单位注释：代码与前端实际按 kgCO2e 存储/展示。
-- 3) 新增省厅「护照初审」菜单与接口权限，并授权给省厅角色。
ALTER TABLE agency_review
  MODIFY COLUMN agency_id BIGINT UNSIGNED NULL COMMENT '核查机构id(NULL为待领取)';

ALTER TABLE ent_product_footprint
  MODIFY COLUMN total_co2e DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '总排放(kgCO2e)',
  MODIFY COLUMN per_unit DECIMAL(18,6) NOT NULL DEFAULT 0 COMMENT '单位产品碳足迹(kgCO2e/功能单位)';

INSERT IGNORE INTO sys_permission
  (id,parent_id,perm_type,perm_code,perm_name,route_path,component,icon,sort,visible,status,create_time,update_time,deleted)
VALUES
  (210,2,'MENU','gov:passport','护照初审','/gov/passport',NULL,'Stamp',210,1,'ENABLED',NOW(),NOW(),0),
  (3209,210,'API','api:gov:passport','护照初审','/api/v1/gov/passport/**',NULL,NULL,938,0,'ENABLED',NOW(),NOW(),0);

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, 210 FROM sys_role r
WHERE r.role_code IN ('GOV_ADMIN','GOV_REVIEWER','GOV_INSPECTOR') AND r.deleted = 0;

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, 3209 FROM sys_role r
WHERE r.role_code IN ('GOV_ADMIN','GOV_REVIEWER','GOV_INSPECTOR') AND r.deleted = 0;

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p ON p.id IN (210, 3209)
WHERE r.role_code = 'SUPER_ADMIN' AND r.deleted = 0;
