-- V40：API Key 过期策略与演示占位 Key 清理
-- 1) 给存量 ACTIVE Key 补默认 365 天过期时间，消除永久有效 Key；
-- 2) 移除 V7 插入的两条不可用演示占位 Key（hash 为占位值，从未可用于调用）；
-- 3) 默认 scope 增加 open:passport，使新建 Key 可直接调用护照开放接口。
UPDATE `sys_api_key`
SET `expire_time` = DATE_ADD(NOW(), INTERVAL 365 DAY)
WHERE `status` = 'ACTIVE' AND `expire_time` IS NULL;

DELETE FROM `sys_api_key`
WHERE `key_name` IN ('Demo Enterprise Key', 'Demo Agency Key')
  AND (`api_key_hash` = 'a1b2c3d4e5f67890a1b2c3d4e5f67890a1b2c3d4e5f67890a1b2c3d4e5f67890'
       OR `api_key_hash` = '0000000000000000000000000000000000000000000000000000000000000000');

UPDATE `sys_config`
SET `config_value` = 'open:read,open:passport,open:verify', `update_time` = NOW()
WHERE `config_key` = 'openapi.default.scope';
