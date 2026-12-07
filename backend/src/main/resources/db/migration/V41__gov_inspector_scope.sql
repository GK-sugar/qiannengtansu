-- V41：收敛 GOV_INSPECTOR 省厅执法员权限
-- 执法员仅保留态势大屏、核查派单、移动打卡、标准库；
-- 收回初审、因子库、电子签章、核查工作台写接口、注册审批、护照初审。
DELETE rp FROM `sys_role_permission` rp
JOIN `sys_role` r ON r.id = rp.`role_id`
JOIN `sys_permission` p ON p.id = rp.`permission_id`
WHERE r.`role_code` = 'GOV_INSPECTOR'
  AND (p.`perm_code` IN (
        'api:gov:review', 'api:gov:factors', 'api:gov:seal',
        'api:gov:verification', 'api:gov:register', 'api:gov:passport')
       OR p.`id` IN (205, 210));
