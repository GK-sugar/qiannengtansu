-- V48：真实在线会话数据源
-- 认证仍为无状态 JWT；过滤器按分钟级节流刷新 last_active_time，
-- 管理端按最近活跃时间统计在线会话，不伪造 Redis 会话。
ALTER TABLE `sys_user`
  ADD COLUMN `last_active_time` DATETIME DEFAULT NULL COMMENT '最近活跃时间(在线会话统计)' AFTER `last_login_ip`;
