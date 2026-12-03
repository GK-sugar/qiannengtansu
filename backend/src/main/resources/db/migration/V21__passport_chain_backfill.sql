-- V21：为全部演示护照补写真实哈希链存证（承接 V20 锚点对账）
-- V20 仅对齐了「已有链上区块」的护照；其余 33 张护照无链上区块，公开验真如实显示差异。
-- 本迁移按全局链尾顺序为其补写 PASSPORT 区块：
--   h(i) = SHA256(salt ‖ h(i-1) ‖ SHA256(payload_i ‖ salt))，与后端 HashChainServiceImpl 完全一致，
--   payload 与 V3 种子格式相同（signer / status / total_co2e），随后统一对齐 hash_value 锚点。
DROP PROCEDURE IF EXISTS v21_append_passport_blocks;

CREATE PROCEDURE v21_append_passport_blocks()
BEGIN
    DECLARE v_done INT DEFAULT 0;
    DECLARE v_pid BIGINT;
    DECLARE v_no VARCHAR(64);
    DECLARE v_signer VARCHAR(255);
    DECLARE v_status VARCHAR(16);
    DECLARE v_total DECIMAL(20, 6);
    DECLARE v_seq BIGINT;
    DECLARE v_prev CHAR(64);
    DECLARE v_payload LONGTEXT;
    DECLARE v_data CHAR(64);
    DECLARE cur CURSOR FOR
        SELECT p.id, p.passport_no, IFNULL(p.signer_name, ''), p.status, p.total_co2e
        FROM carbon_passport p
        WHERE NOT EXISTS (SELECT 1 FROM sys_hash_chain h WHERE h.biz_type = 'PASSPORT' AND h.biz_id = p.id)
        ORDER BY p.id;
    DECLARE CONTINUE HANDLER FOR NOT FOUND SET v_done = 1;

    SELECT MAX(block_seq) INTO v_seq FROM sys_hash_chain;
    SELECT data_hash INTO v_prev FROM sys_hash_chain WHERE block_seq = v_seq;

    OPEN cur;
    lp: LOOP
        FETCH cur INTO v_pid, v_no, v_signer, v_status, v_total;
        IF v_done = 1 THEN LEAVE lp; END IF;
        SET v_payload = CONCAT('{"signer": "', REPLACE(v_signer, '"', ''), '", "status": "', v_status, '", "total_co2e": ', CAST(v_total AS CHAR), '}');
        SET v_seq = v_seq + 1;
        SET v_data = SHA2(CONCAT('QNCT-SITE-SALT-2026', v_prev, SHA2(CONCAT(v_payload, 'QNCT-SITE-SALT-2026'), 256)), 256);
        INSERT INTO sys_hash_chain (block_seq, prev_hash, data_hash, biz_type, biz_id, biz_no, payload_json)
        VALUES (v_seq, v_prev, v_data, 'PASSPORT', v_pid, v_no, v_payload);
        SET v_prev = v_data;
    END LOOP;
    CLOSE cur;
END;

CALL v21_append_passport_blocks();
DROP PROCEDURE v21_append_passport_blocks;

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
) last_blk ON last_blk.biz_id = p.id
SET p.hash_value = last_blk.data_hash;
