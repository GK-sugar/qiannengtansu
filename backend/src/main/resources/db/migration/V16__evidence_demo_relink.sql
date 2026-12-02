-- ============================================================================
-- Flyway Migration: V16__evidence_demo_relink
-- 日期: 2026-12-02
-- 背景: V14 的演示证据挂在不存在的业务 id（REPORT 1 / PASSPORT 48 / DECLARATION 12），
--       且因重复执行产生了成对重复行。本迁移删除这些悬空演示行，改挂到真实业务对象：
--       报告 5320(1001) / 5314(1002)、护照 6004(1002)、产品足迹 4(1001)、化验单 4001(1001)。
-- ============================================================================

-- 1) 清理 V14 悬空/重复演示行（按业务键，不动其他数据）
DELETE FROM `ent_evidence_chain`
 WHERE (`biz_type`='REPORT' AND `biz_id`=1)
    OR (`biz_type`='PASSPORT' AND `biz_id`=48)
    OR (`biz_type`='DECLARATION' AND `biz_id`=12);

-- 2) 核算报告 5320（企业 1001）证据链
INSERT INTO `ent_evidence_chain` (`biz_type`,`biz_id`,`evidence_type`,`ticket_no`,`material_name`,`amount`,`remark`,`sort`,`org_id`)
SELECT 'REPORT', r.id, 'INVOICE', 'INV-2026-COAL-001', '原煤', 486000.000, '增值税专用发票（演示：精煤出口批次）', 1, r.org_id
FROM `carbon_report` r WHERE r.id=5320 AND r.deleted=0
  AND NOT EXISTS (SELECT 1 FROM `ent_evidence_chain` e WHERE e.biz_type='REPORT' AND e.biz_id=5320 AND e.ticket_no='INV-2026-COAL-001');

INSERT INTO `ent_evidence_chain` (`biz_type`,`biz_id`,`evidence_type`,`ticket_no`,`material_name`,`amount`,`remark`,`sort`,`org_id`)
SELECT 'REPORT', r.id, 'WEIGHT_TICKET', 'WT-2026-11-01~24', '原煤', 732.000, '24 张电子磅单汇总（演示）', 2, r.org_id
FROM `carbon_report` r WHERE r.id=5320 AND r.deleted=0
  AND NOT EXISTS (SELECT 1 FROM `ent_evidence_chain` e WHERE e.biz_type='REPORT' AND e.biz_id=5320 AND e.ticket_no='WT-2026-11-01~24');

INSERT INTO `ent_evidence_chain` (`biz_type`,`biz_id`,`evidence_type`,`ticket_no`,`material_name`,`amount`,`remark`,`sort`,`org_id`)
SELECT 'REPORT', r.id, 'TRANSPORT', 'WL-2026-1128-001', '原煤运输', 320.500, '公路运输 六盘水→贵阳 320.5km（演示）', 3, r.org_id
FROM `carbon_report` r WHERE r.id=5320 AND r.deleted=0
  AND NOT EXISTS (SELECT 1 FROM `ent_evidence_chain` e WHERE e.biz_type='REPORT' AND e.biz_id=5320 AND e.ticket_no='WL-2026-1128-001');

INSERT INTO `ent_evidence_chain` (`biz_type`,`biz_id`,`evidence_type`,`ticket_no`,`material_name`,`amount`,`remark`,`sort`,`org_id`,`lab_report_id`)
SELECT 'REPORT', r.id, 'LAB_REPORT', 'LAB-2026-1001', '原煤化验', NULL, '低位发热量 23.45MJ/kg，灰分 12.3%，全硫 0.62%（演示）', 4, r.org_id, 4001
FROM `carbon_report` r WHERE r.id=5320 AND r.deleted=0
  AND NOT EXISTS (SELECT 1 FROM `ent_evidence_chain` e WHERE e.biz_type='REPORT' AND e.biz_id=5320 AND e.ticket_no='LAB-2026-1001');

-- 3) 核算报告 5314（企业 1002）
INSERT INTO `ent_evidence_chain` (`biz_type`,`biz_id`,`evidence_type`,`ticket_no`,`material_name`,`amount`,`remark`,`sort`,`org_id`)
SELECT 'REPORT', r.id, 'INVOICE', 'INV-2026-AL-001', '铝锭原料', 1280000.000, '电解铝液采购发票（演示）', 1, r.org_id
FROM `carbon_report` r WHERE r.id=5314 AND r.deleted=0
  AND NOT EXISTS (SELECT 1 FROM `ent_evidence_chain` e WHERE e.biz_type='REPORT' AND e.biz_id=5314 AND e.ticket_no='INV-2026-AL-001');

INSERT INTO `ent_evidence_chain` (`biz_type`,`biz_id`,`evidence_type`,`ticket_no`,`material_name`,`amount`,`remark`,`sort`,`org_id`)
SELECT 'REPORT', r.id, 'TRANSPORT', 'WL-2026-1130-002', '铝锭运输', 1500.000, '铁路 贵阳→深圳盐田港 1500km（演示）', 2, r.org_id
FROM `carbon_report` r WHERE r.id=5314 AND r.deleted=0
  AND NOT EXISTS (SELECT 1 FROM `ent_evidence_chain` e WHERE e.biz_type='REPORT' AND e.biz_id=5314 AND e.ticket_no='WL-2026-1130-002');

-- 4) 碳足迹护照 6004（企业 1002）
INSERT INTO `ent_evidence_chain` (`biz_type`,`biz_id`,`evidence_type`,`ticket_no`,`material_name`,`amount`,`remark`,`sort`,`org_id`)
SELECT 'PASSPORT', p.id, 'INVOICE', 'INV-2026-AL-VAT-008', '铝锭销售', 16430000.000, '含 13% 增值税，出口退税（演示）', 1, p.org_id
FROM `carbon_passport` p WHERE p.id=6004
  AND NOT EXISTS (SELECT 1 FROM `ent_evidence_chain` e WHERE e.biz_type='PASSPORT' AND e.biz_id=6004 AND e.ticket_no='INV-2026-AL-VAT-008');

INSERT INTO `ent_evidence_chain` (`biz_type`,`biz_id`,`evidence_type`,`ticket_no`,`material_name`,`amount`,`remark`,`sort`,`org_id`)
SELECT 'PASSPORT', p.id, 'WEIGHT_TICKET', 'WT-2026-AL-A01', '铝锭产品', 158.450, '出口过磅单，净重 158.45 吨（演示）', 2, p.org_id
FROM `carbon_passport` p WHERE p.id=6004
  AND NOT EXISTS (SELECT 1 FROM `ent_evidence_chain` e WHERE e.biz_type='PASSPORT' AND e.biz_id=6004 AND e.ticket_no='WT-2026-AL-A01');

INSERT INTO `ent_evidence_chain` (`biz_type`,`biz_id`,`evidence_type`,`ticket_no`,`material_name`,`amount`,`remark`,`sort`,`org_id`)
SELECT 'PASSPORT', p.id, 'REPORT_PHOTO', 'PHOTO-PORT-001', '出口港口照片', NULL, '深圳盐田港装船照片（演示）', 3, p.org_id
FROM `carbon_passport` p WHERE p.id=6004
  AND NOT EXISTS (SELECT 1 FROM `ent_evidence_chain` e WHERE e.biz_type='PASSPORT' AND e.biz_id=6004 AND e.ticket_no='PHOTO-PORT-001');

-- 5) 产品碳足迹 4（企业 1001，焦炭）
INSERT INTO `ent_evidence_chain` (`biz_type`,`biz_id`,`evidence_type`,`ticket_no`,`material_name`,`amount`,`remark`,`sort`,`org_id`)
SELECT 'DECLARATION', f.id, 'INVOICE', 'INV-2026-PE-001', '焦炭原料', 560000.000, '原料采购发票（演示）', 1, f.org_id
FROM `ent_product_footprint` f WHERE f.id=4
  AND NOT EXISTS (SELECT 1 FROM `ent_evidence_chain` e WHERE e.biz_type='DECLARATION' AND e.biz_id=4 AND e.ticket_no='INV-2026-PE-001');

INSERT INTO `ent_evidence_chain` (`biz_type`,`biz_id`,`evidence_type`,`ticket_no`,`material_name`,`amount`,`remark`,`sort`,`org_id`)
SELECT 'DECLARATION', f.id, 'TRANSPORT', 'WL-2026-1130-004', '焦炭运输', 960.000, '公路 六盘水→佛山三水 960km（演示）', 2, f.org_id
FROM `ent_product_footprint` f WHERE f.id=4
  AND NOT EXISTS (SELECT 1 FROM `ent_evidence_chain` e WHERE e.biz_type='DECLARATION' AND e.biz_id=4 AND e.ticket_no='WL-2026-1130-004');
