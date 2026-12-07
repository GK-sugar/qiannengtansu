package db.migration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.util.Sha256Util;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 修复 issue #38：种子哈希链 401–483 的 PASSPORT payload 与
 * carbon_passport 记录不一致，并重算整段种子链哈希。
 *
 * 注意：V23 会在种子链后追加到 516 块，因此迁移顺序下 V35 的“恰好 83 块”
 * 条件通常不满足，实际由 V44__RepairChainSalt 统一按运行时盐修复 401–516。
 * V35 仅保留给“只跑到 V35 的精确种子链”场景，其余情况记录 INFO 后跳过。
 */
public class V35__RepairDemoChain extends BaseJavaMigration {

    private static final Logger log = LoggerFactory.getLogger(V35__RepairDemoChain.class);
    private static final String DEFAULT_SALT = "QNCT-SITE-SALT-2026";
    private static final String GENESIS = "0".repeat(64);
    private static final int SEED_MIN = 401;
    private static final int SEED_MAX = 483;
    private static final int PASSPORT_END = 415;

    @Override
    public void migrate(Context context) throws Exception {
        Connection conn = context.getConnection();
        long count;
        long min;
        long max;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*), MIN(block_seq), MAX(block_seq) FROM sys_hash_chain");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            count = rs.getLong(1);
            min = rs.getLong(2);
            max = rs.getLong(3);
        }
        boolean exactSeedChain = count == (SEED_MAX - SEED_MIN + 1L) && min == SEED_MIN && max == SEED_MAX;
        if (!exactSeedChain) {
            if (min == SEED_MIN && max > SEED_MAX) {
                log.info("[V35] 种子链已由 V23 扩展到 {} 块，V35 跳过，由 V44 统一按运行时盐修复 401–516", max);
            } else {
                log.info("[V35] 当前链不在 V35 处理范围（count={}, min={}, max={}），跳过并由 V44 兜底", count, min, max);
            }
            return;
        }

        String salt = resolveSalt();
        ObjectMapper mapper = new ObjectMapper();
        Map<Long, Map<String, Object>> passports = loadPassports(conn);
        List<Block> blocks = loadBlocks(conn);
        List<PassportHash> passportHashes = new ArrayList<>();

        String running = GENESIS;
        try (PreparedStatement updateBlock = conn.prepareStatement(
                "UPDATE sys_hash_chain SET prev_hash=?, data_hash=?, payload_json=? WHERE block_seq=?")) {
            for (Block block : blocks) {
                String payloadJson = block.payloadJson;
                if (block.blockSeq >= SEED_MIN && block.blockSeq <= PASSPORT_END) {
                    Map<String, Object> passport = passports.get(block.bizId);
                    if (passport == null) {
                        throw new IllegalStateException("种子链修复失败：缺少护照 id=" + block.bizId);
                    }
                    payloadJson = mapper.writeValueAsString(new TreeMap<>(passport));
                }
                String dataHash = Sha256Util.hex(salt + running
                        + Sha256Util.hex(payloadJson + salt));
                updateBlock.setString(1, running);
                updateBlock.setString(2, dataHash);
                updateBlock.setString(3, payloadJson);
                updateBlock.setLong(4, block.blockSeq);
                updateBlock.addBatch();
                if (block.blockSeq >= SEED_MIN && block.blockSeq <= PASSPORT_END) {
                    passportHashes.add(new PassportHash(block.bizId, dataHash));
                }
                running = dataHash;
            }
            updateBlock.executeBatch();
        }

        try (PreparedStatement updatePassport = conn.prepareStatement(
                "UPDATE carbon_passport SET hash_value=? WHERE id=?")) {
            for (PassportHash item : passportHashes) {
                updatePassport.setString(1, item.hash);
                updatePassport.setLong(2, item.passportId);
                updatePassport.addBatch();
            }
            updatePassport.executeBatch();
        }

        if (tableExists(conn, "sys_chain_sequence")) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE sys_chain_sequence SET next_seq = GREATEST(next_seq, "
                            + "(SELECT COALESCE(MAX(block_seq), 0) + 1 FROM sys_hash_chain)) WHERE id = 1")) {
                ps.executeUpdate();
            }
        }
        log.info("[V35] 种子链修复完成：{} 块，护照 payload {} 条", blocks.size(), passportHashes.size());
    }

    private String resolveSalt() {
        String salt = System.getenv("HASH_SALT");
        if (salt == null || salt.isBlank()) {
            salt = System.getProperty("HASH_SALT");
        }
        return salt == null || salt.isBlank() ? DEFAULT_SALT : salt;
    }

    private Map<Long, Map<String, Object>> loadPassports(Connection conn) throws Exception {
        Map<Long, Map<String, Object>> result = new LinkedHashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, passport_no, product_name, standard, total_co2e, intensity, status "
                        + "FROM carbon_passport WHERE id >= 6001 AND id <= 6060");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("passportNo", rs.getString("passport_no"));
                payload.put("productName", rs.getString("product_name"));
                payload.put("standard", rs.getString("standard"));
                BigDecimal total = rs.getBigDecimal("total_co2e");
                payload.put("totalCo2e", total);
                payload.put("intensity", rs.getBigDecimal("intensity"));
                payload.put("status", rs.getString("status"));
                result.put(rs.getLong("id"), payload);
            }
        }
        return result;
    }

    private List<Block> loadBlocks(Connection conn) throws Exception {
        List<Block> result = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT block_seq, biz_type, biz_id, payload_json FROM sys_hash_chain ORDER BY block_seq");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(new Block(rs.getLong("block_seq"), rs.getString("biz_type"),
                        rs.getLong("biz_id"), rs.getString("payload_json")));
            }
        }
        return result;
    }

    private boolean tableExists(Connection conn, String table) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM information_schema.tables "
                        + "WHERE table_schema = DATABASE() AND table_name = ?")) {
            ps.setString(1, table);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }

    private record Block(long blockSeq, String bizType, long bizId, String payloadJson) {
    }

    private record PassportHash(long passportId, String hash) {
    }
}
