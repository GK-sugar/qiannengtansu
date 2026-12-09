package com.qnct.migration;

import com.qnct.util.Sha256Util;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * CI 迁移门禁：在一个空 MySQL 库上执行 V1 -> 最新版 Flyway 迁移并 validate。
 *
 * 本地默认跳过（没有 CI_MYSQL_URL）；CI 的 migration job 注入该变量后执行：
 *   mvn -B -Dtest=FlywayMigrationCheckTest test
 *
 * 注意：这里故意不使用 application.yml 的 baseline-version=3，
 * 而是 baselineOnMigrate(false) + 空库，确保 V1 也会被执行。
 */
@EnabledIfEnvironmentVariable(named = "CI_MYSQL_URL", matches = ".+")
class FlywayMigrationCheckTest {

    private static final String[] REQUIRED_TABLES = {
            // V6
            "methodology_library", "policy_document", "compliance_calendar",
            // V7
            "ref_cn_product", "cbam_verification_report", "cbam_certificate",
            "energy_benchmark", "sys_api_key", "sc_scope3_rule",
            // V12 / V19
            "ent_evidence_chain", "sys_audit_snapshot"
    };

    @Test
    void emptyDatabaseMigratesFromV1ToLatestAndValidates() throws Exception {
        String url = System.getenv("CI_MYSQL_URL");
        String user = envOrDefault("CI_MYSQL_USER", "root");
        String password = envOrDefault("CI_MYSQL_PASSWORD", "root");

        // 前置条件：CI 新建的库必须为空，否则“空库 V1 -> 最新”的结论不成立。
        try (Connection connection = DriverManager.getConnection(url, user, password);
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(
                     "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()")) {
            assertTrue(result.next(), "无法读取 information_schema.tables");
            assertEquals(0, result.getInt(1),
                    "CI 数据库必须为空库；请确认 MySQL service 每次都是全新实例");
        }

        Flyway flyway = Flyway.configure()
                .dataSource(url, user, password)
                .locations("classpath:db/migration")
                .baselineOnMigrate(false)
                .cleanDisabled(true)
                .load();

        flyway.migrate();
        flyway.validate();

        MigrationInfo current = flyway.info().current();
        assertNotNull(current, "Flyway 迁移后必须存在当前版本");
        assertTrue(versionAtLeast(current.getVersion().getVersion(), 20),
                "当前版本应至少为 V20，实际为 " + current.getVersion());
        assertEquals(0, flyway.info().pending().length, "迁移后不应有 pending migration");

        List<String> appliedVersions = new ArrayList<>();
        for (MigrationInfo info : flyway.info().applied()) {
            appliedVersions.add(info.getVersion().getVersion());
        }
        assertTrue(appliedVersions.contains("1"), "空库迁移必须包含 V1，实际=" + appliedVersions);
        assertTrue(appliedVersions.contains("6"), "空库迁移必须包含 V6");
        assertTrue(appliedVersions.contains("7"), "空库迁移必须包含 V7");
        assertTrue(appliedVersions.contains("12"), "空库迁移必须包含 V12");
        assertTrue(appliedVersions.contains("20"), "空库迁移必须包含 V20");

        try (Connection connection = DriverManager.getConnection(url, user, password);
             Statement statement = connection.createStatement()) {
            for (String table : REQUIRED_TABLES) {
                try (ResultSet result = statement.executeQuery(
                        "SELECT COUNT(*) FROM information_schema.tables "
                                + "WHERE table_schema = DATABASE() AND table_name = '" + table + "'")) {
                    assertTrue(result.next());
                    assertEquals(1, result.getInt(1), "缺少迁移表：" + table);
                }
            }

            try (ResultSet result = statement.executeQuery(
                    "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 0")) {
                assertTrue(result.next());
                assertEquals(0, result.getInt(1), "flyway_schema_history 中存在失败记录");
            }

            // V31：发现项必须带 org_id 且建立市州范围索引，EPD（task_id 为 NULL）发现项才能被 REGION 统计
            try (ResultSet result = statement.executeQuery(
                    "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE table_schema = DATABASE() "
                            + "AND table_name = 'gov_verification_finding' AND column_name = 'org_id'")) {
                assertTrue(result.next());
                assertEquals(1, result.getInt(1), "V31 未创建 gov_verification_finding.org_id");
            }
            try (ResultSet result = statement.executeQuery(
                    "SELECT COUNT(*) FROM information_schema.STATISTICS WHERE table_schema = DATABASE() "
                            + "AND table_name = 'gov_verification_finding' AND index_name = 'idx_finding_org'")) {
                assertTrue(result.next());
                assertTrue(result.getInt(1) >= 1, "V31 未创建 idx_finding_org 索引");
            }

            // V32：核算报告按 (org_id, product_id, period) 唯一归档（复合索引在 STATISTICS 中每个列一行）
            try (ResultSet result = statement.executeQuery(
                    "SELECT COUNT(*) FROM information_schema.STATISTICS WHERE table_schema = DATABASE() "
                            + "AND table_name = 'carbon_report' AND index_name = 'uk_report_org_product_period' "
                            + "AND non_unique = 0")) {
                assertTrue(result.next());
                assertEquals(3, result.getInt(1), "V32 未创建 carbon_report 三列唯一归档键");
            }

            // V33：哈希链序号分配表单行存在，且 next_seq 大于当前最大 block_seq
            try (ResultSet result = statement.executeQuery(
                    "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() "
                            + "AND table_name = 'sys_chain_sequence'")) {
                assertTrue(result.next());
                assertEquals(1, result.getInt(1), "V33 未创建 sys_chain_sequence");
            }
            try (ResultSet result = statement.executeQuery(
                    "SELECT s.next_seq, COALESCE((SELECT MAX(block_seq) FROM sys_hash_chain), 0) "
                            + "FROM sys_chain_sequence s WHERE s.id = 1")) {
                assertTrue(result.next(), "V33 未初始化 sys_chain_sequence");
                assertTrue(result.getLong(1) > result.getLong(2), "V33 next_seq 必须大于当前最大 block_seq");
            }

            // V34/V35：种子数据修复与种子链重算
            try (ResultSet result = statement.executeQuery(
                    "SELECT COUNT(*) FROM carbon_report WHERE hash_value IS NOT NULL "
                            + "AND hash_value NOT REGEXP '^[0-9a-fA-F]{64}$'")) {
                assertTrue(result.next());
                assertEquals(0, result.getInt(1), "V34 仍有非 64 位 hex 的报告 hash");
            }
            try (ResultSet result = statement.executeQuery(
                    "SELECT COUNT(*) FROM ent_logistics_trip t LEFT JOIN sc_material_flow f "
                            + "ON f.id = t.sc_flow_id WHERE t.sc_flow_id IS NOT NULL AND f.id IS NULL")) {
                assertTrue(result.next());
                assertEquals(0, result.getInt(1), "V34 仍有悬空物流 sc_flow_id");
            }
            try (ResultSet result = statement.executeQuery(
                    "SELECT COUNT(*) FROM ent_cbam_declaration d JOIN ent_cbam_installation i "
                            + "ON i.id = d.installation_id WHERE d.org_id <> i.org_id")) {
                assertTrue(result.next());
                assertEquals(0, result.getInt(1), "V34 CBAM 申报与设施归属企业不一致");
            }
            try (ResultSet result = statement.executeQuery(
                    "SELECT COUNT(*) FROM compliance_calendar "
                            + "WHERE deadline_md NOT REGEXP '^([0-9]{2}-[0-9]{2}|[0-9]{4}-[0-9]{2}-[0-9]{2})$'")) {
                assertTrue(result.next());
                assertEquals(0, result.getInt(1), "V34 合规日历仍有不可解析 deadline（支持 MM-dd 或 YYYY-MM-DD）");
            }

            // V36：有产品的企业，活动数据 product_id 应已回填，且不能悬空
            try (ResultSet result = statement.executeQuery(
                    "SELECT COUNT(*) FROM ent_activity_data a WHERE a.deleted = 0 "
                            + "AND a.product_id IS NULL AND EXISTS (SELECT 1 FROM ent_product p "
                            + "WHERE p.org_id = a.org_id AND p.deleted = 0)")) {
                assertTrue(result.next());
                assertEquals(0, result.getInt(1), "V36 仍有可归属企业活动数据 product_id 为 NULL");
            }
            try (ResultSet result = statement.executeQuery(
                    "SELECT COUNT(*) FROM ent_activity_data a LEFT JOIN ent_product p "
                            + "ON p.id = a.product_id WHERE a.product_id IS NOT NULL AND p.id IS NULL")) {
                assertTrue(result.next());
                assertEquals(0, result.getInt(1), "V36 活动数据 product_id 悬空");
            }

            // V37：collation 统一、task_id 置空、索引清理
            try (ResultSet result = statement.executeQuery(
                    "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() "
                            + "AND table_name IN ('cbam_certificate','cbam_verification_report','compliance_calendar',"
                            + "'energy_benchmark','methodology_library','nat_emission_year','nat_sector_emission',"
                            + "'policy_document','prov_emission_year','ref_cn_product','sc_scope3_rule','sys_api_key') "
                            + "AND table_collation <> 'utf8mb4_unicode_ci'")) {
                assertTrue(result.next());
                assertEquals(0, result.getInt(1), "V37 仍有非 utf8mb4_unicode_ci 表");
            }
            try (ResultSet result = statement.executeQuery(
                    "SELECT COUNT(*) FROM carbon_report WHERE task_id IS NOT NULL")) {
                assertTrue(result.next());
                assertEquals(0, result.getInt(1), "V37 carbon_report.task_id 未置空");
            }
            try (ResultSet result = statement.executeQuery(
                    "SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = DATABASE() AND ("
                            + "(table_name='energy_benchmark' AND index_name='idx_industry') OR "
                            + "(table_name='ent_product' AND index_name='idx_product_org') OR "
                            + "(table_name='sys_dict_item' AND index_name='idx_dict_item_code') OR "
                            + "(table_name='sys_hash_chain' AND index_name='idx_chain_biz'))")) {
                assertTrue(result.next());
                assertEquals(0, result.getInt(1), "V37 冗余前缀索引未删除");
            }

            // V38：关键外键存在
            try (ResultSet result = statement.executeQuery(
                    "SELECT COUNT(DISTINCT constraint_name) FROM information_schema.table_constraints "
                            + "WHERE constraint_schema = DATABASE() AND constraint_type = 'FOREIGN KEY'")) {
                assertTrue(result.next());
                assertTrue(result.getInt(1) >= 11, "V38 关键外键数量不足");
            }

            String salt = System.getenv("HASH_SALT");
            if (salt == null || salt.isBlank()) {
                salt = "QNCT-SITE-SALT-2026";
            }
            String running = "0".repeat(64);
            int blocks = 0;
            int bad = 0;
            try (ResultSet result = statement.executeQuery(
                    "SELECT prev_hash, data_hash, payload_json FROM sys_hash_chain ORDER BY block_seq")) {
                while (result.next()) {
                    String prev = result.getString(1);
                    String data = result.getString(2);
                    String payload = result.getString(3);
                    String calc = Sha256Util.hex(salt + running + Sha256Util.hex(payload + salt));
                    if (!running.equals(prev) || !calc.equals(data)) {
                        bad++;
                    }
                    running = data;
                    blocks++;
                }
            }
            assertEquals(0, bad, "V35 种子链验链失败");
            assertTrue(blocks >= 83, "V35 种子链区块数不足");
        }
    }

    private static String envOrDefault(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? defaultValue : value;
    }

    private static boolean versionAtLeast(String version, int minimum) {
        try {
            return Integer.parseInt(version) >= minimum;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
