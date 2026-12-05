-- V29：护照申请快照字段
-- 背景：企业申请应写入 passport_application，签发后才写 carbon_passport。
-- 现有 passport_application 只有 product_id / apply_type，无法保留用户填写的产品名和适用标准。
-- 新增两个可空快照列，历史数据保持 NULL，由查询继续回退到 ent_product / carbon_passport / apply_type。
ALTER TABLE passport_application
  ADD COLUMN product_name VARCHAR(128) DEFAULT NULL COMMENT '申请产品名称快照' AFTER product_id,
  ADD COLUMN standard VARCHAR(64) DEFAULT NULL COMMENT '申请适用标准快照' AFTER apply_type;
