-- V51：国家级终审队列与护照申请实况对齐
-- 背景：V3 演示种子预先写入了 nat_final_issue PENDING 行，但这些申请单实际处于
--   ISSUED（已签发）/ AGENCY_REJECTED（核查退回）/ PENDING_GOV（省厅初审）等状态，
--   国家级终审队列因此混入已签发与未过核查的申请，点击「通过并签发」必然 409。
-- 本迁移按 passport_application / carbon_passport 的真实状态单向修正队列，不新增业务表。

-- 1) 已签发且已有护照：队列行回填 APPROVED 与护照、验真令牌、链上区块号
UPDATE nat_final_issue n
JOIN passport_application a
  ON a.application_no = n.application_no AND a.deleted = 0
JOIN carbon_passport p
  ON p.id = (SELECT MAX(p2.id) FROM carbon_passport p2 WHERE p2.application_id = a.id)
LEFT JOIN (
    SELECT h.biz_id, h.block_seq
    FROM sys_hash_chain h
    JOIN (
        SELECT biz_id, MAX(block_seq) AS max_seq
        FROM sys_hash_chain
        WHERE biz_type = 'PASSPORT'
        GROUP BY biz_id
    ) t ON t.biz_id = h.biz_id AND t.max_seq = h.block_seq
    WHERE h.biz_type = 'PASSPORT'
) last ON last.biz_id = p.id
SET n.status = 'APPROVED',
    n.passport_no = p.passport_no,
    n.verify_token = p.verify_token,
    n.hash_chain_seq = COALESCE(last.block_seq, n.hash_chain_seq),
    n.signer_name = COALESCE(n.signer_name, p.signer_name),
    n.issue_time = COALESCE(n.issue_time, p.issue_time),
    n.update_time = NOW()
WHERE n.status = 'PENDING'
  AND n.deleted = 0
  AND a.status = 'ISSUED';

-- 2) 核查 / 省厅已退回：队列行改为 REJECTED，保留驳回痕迹
UPDATE nat_final_issue n
JOIN passport_application a
  ON a.application_no = n.application_no AND a.deleted = 0
SET n.status = 'REJECTED',
    n.update_time = NOW()
WHERE n.status = 'PENDING'
  AND n.deleted = 0
  AND a.status IN ('AGENCY_REJECTED', 'GOV_REJECTED', 'REJECTED');

-- 3) 尚未进入国家级终审阶段（DRAFT / PENDING_GOV / PENDING_AGENCY 等）或申请单缺失：
--    删除队列行（不是软删，避免 uk_nat_issue_app 阻塞后续复核通过时的真实入队）。
--    允许保留的只有 PENDING_NATIONAL（核查通过待终审）与 ISSUED（由第 1 步转 APPROVED）。
DELETE n
FROM nat_final_issue n
LEFT JOIN passport_application a
  ON a.application_no = n.application_no AND a.deleted = 0
WHERE n.status = 'PENDING'
  AND n.deleted = 0
  AND (a.id IS NULL OR a.status NOT IN ('PENDING_NATIONAL', 'ISSUED'));
