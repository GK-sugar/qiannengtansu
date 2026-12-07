package com.qnct.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ISSUE-54 回归：空壳表与死 Mapper 通过 V45 清理，README 不再声称保留未接线表。
 */
class DeadTableCleanupTest {

    @Test
    void migrationDropsDeadTablesAndMapperIsRemoved() throws Exception {
        String sql = Files.readString(Path.of("../backend/src/main/resources/db/migration/V45__drop_dead_tables.sql"));

        for (String table : new String[]{
                "ent_facility", "sc_supplier_contract", "ent_rectify_budget", "sys_server_metric"}) {
            assertTrue(sql.contains("DROP TABLE IF EXISTS `" + table + "`"), table);
        }
        assertFalse(Files.exists(Path.of("src/main/java/com/qnct/entity/EntRectifyBudget.java")));
        assertFalse(Files.exists(Path.of("src/main/java/com/qnct/mapper/EntRectifyBudgetMapper.java")));
    }

    @Test
    void cleanupScriptDoesNotReferenceDroppedTables() throws Exception {
        String script = Files.readString(Path.of("../sql/cleanup_demo_data.sql"));
        for (String table : new String[]{
                "ent_facility", "sc_supplier_contract", "ent_rectify_budget", "sys_server_metric"}) {
            assertFalse(script.contains("TRUNCATE TABLE " + table + ";"), table);
        }
        assertTrue(script.contains("适用版本：V45"));
    }

    @Test
    void readmeReflectsCleanup() throws Exception {
        String readme = Files.readString(Path.of("../README.md"));
        assertTrue(readme.contains("空壳表清理（V45）"));
        assertTrue(readme.contains("65 张业务表"));
        assertFalse(readme.contains("预留未接线表（保留）"));
    }
}
