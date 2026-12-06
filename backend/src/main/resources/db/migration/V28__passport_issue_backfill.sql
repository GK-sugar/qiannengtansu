-- V28：终审签发护照持久化回填
-- 背景：
--   1) PassportService.issue() 历史上只把护照放在内存中，未写 carbon_passport；
--   2) 哈希链区块 biz_id 固定为 1000000041，公开验真按 carbon_passport.id 查链必然失败。
-- 本迁移只回填「申请单可确定、且已有真实链块」的历史 APPROVED 记录，不伪造链上存证。
-- 没有真实链块的记录只补护照行，公开验真会如实返回 DISCREPANCY，而不是 404。
-- 单位：nat_final_issue 存 tCO2e，carbon_passport 存 kgCO2e，回填时必须 ×1000。

-- 1) 补建缺失的 carbon_passport 行（仅当 passport_no 尚不存在）
INSERT INTO carbon_passport (
  passport_no, application_id, org_id, product_name, standard,
  total_co2e, intensity, valid_from, valid_to, verify_token,
  signer_name, hash_value, status, issue_time, create_time
)
SELECT
  n.passport_no,
  a.id,
  COALESCE(n.org_id, a.org_id),
  n.product_name,
  'ISO 14067 / CBAM',
  n.total_co2e * 1000,
  n.intensity * 1000,
  DATE(COALESCE(n.issue_time, n.create_time)),
  DATE_ADD(DATE(COALESCE(n.issue_time, n.create_time)), INTERVAL 1 YEAR),
  n.verify_token,
  n.signer_name,
  NULL,
  'VALID',
  COALESCE(n.issue_time, n.create_time),
  COALESCE(n.issue_time, n.create_time)
FROM nat_final_issue n
JOIN passport_application a
  ON a.application_no = n.application_no AND a.deleted = 0
LEFT JOIN carbon_passport p
  ON p.passport_no = n.passport_no
WHERE n.status = 'APPROVED'
  AND n.deleted = 0
  AND n.passport_no IS NOT NULL
  AND n.verify_token IS NOT NULL
  AND n.verify_token <> ''
  AND COALESCE(n.org_id, a.org_id) IS NOT NULL
  AND p.id IS NULL;

-- 2) 把旧固定 biz_id 的 PASSPORT 链块改绑到真实护照主键
UPDATE sys_hash_chain h
JOIN carbon_passport p ON p.passport_no = h.biz_no
SET h.biz_id = p.id
WHERE h.biz_type = 'PASSPORT'
  AND h.biz_id = 1000000041;

-- 3) 回填锚点：hash_value = 该护照链尾区块 data_hash（仅补空值，不覆盖已有锚点）
UPDATE carbon_passport p
JOIN (
    SELECT h.biz_id, h.data_hash
    FROM sys_hash_chain h
    JOIN (
        SELECT biz_id, MAX(block_seq) AS max_seq
        FROM sys_hash_chain
        WHERE biz_type = 'PASSPORT'
        GROUP BY biz_id
    ) t ON t.biz_id = h.biz_id AND t.max_seq = h.block_seq
    WHERE h.biz_type = 'PASSPORT'
) last ON last.biz_id = p.id
SET p.hash_value = last.data_hash
WHERE p.hash_value IS NULL OR p.hash_value = '';

-- 4) 把终审记录上的区块号对齐到真实链尾
UPDATE nat_final_issue n
JOIN carbon_passport p ON p.passport_no = n.passport_no
JOIN (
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
SET n.hash_chain_seq = last.block_seq
WHERE n.status = 'APPROVED'
  AND n.deleted = 0
  AND (n.hash_chain_seq IS NULL OR n.hash_chain_seq <> last.block_seq);
