-- V43：ENT_USER 数据范围明确为企业内 ORG
-- 原 V2 将 ENT_USER 标为 SELF，但企业活动数据/报告按 org_id 协作共享，
-- 为避免“SELF 名义下返回全企业数据”，统一改为 ORG 并更新角色说明。
UPDATE `sys_role`
SET `data_scope` = 'ORG',
    `remark` = '企业用户（企业内协作，共享本企业数据）',
    `update_time` = NOW()
WHERE `role_code` = 'ENT_USER' AND `deleted` = 0;
