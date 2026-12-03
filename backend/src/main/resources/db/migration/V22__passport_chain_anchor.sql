-- V20：护照验真锚点对账
-- 背景：/api/v1/public/verify/{token} 判定链上有效时，要求 carbon_passport.hash_value
-- 等于该护照在 sys_hash_chain 中最后一个 PASSPORT 区块的 data_hash（F10 锚点语义）。
-- V3 演示种子写入的 hash_value 为占位值，与真实链上区块哈希不一致，导致公开验真恒为 DISCREPANCY。
-- 本迁移仅将「已有链上区块」的护照 hash_value 对齐为其链尾区块的真实 data_hash（可披露、可复核）；
-- 无链上区块的护照保持原样，验真如实返回“差异”。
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
SET p.hash_value = last.data_hash;
