-- V42：用户登录令牌版本
-- 改密/停用/锁定用户时递增 token_version，JWT 过滤器每请求比对，旧 token 立即失效。
ALTER TABLE `sys_user`
  ADD COLUMN `token_version` INT NOT NULL DEFAULT 0 COMMENT 'JWT 令牌版本(改密/停用递增)' AFTER `password`;
