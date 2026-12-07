package com.qnct.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ISSUE-45 回归：审计按时间排序走索引，能效年度查询不再对 period 使用函数。 */
class QueryIndexTest {

    @Test
    void auditOperateTimeHasDedicatedIndex() throws Exception {
        String migration = Files.readString(
                Path.of("src/main/resources/db/migration/V49__audit_time_index.sql"));
        assertTrue(migration.contains("idx_audit_operate_time"));
        assertTrue(migration.contains("sys_audit_log"));
    }

    @Test
    void benchmarkYearQueryUsesIndexedMaxPeriod() throws Exception {
        String service = Files.readString(
                Path.of("src/main/java/com/qnct/service/impl/EnergyBenchmarkServiceImpl.java"));
        assertFalse(service.contains("LEFT(period,4)"));
        assertTrue(service.contains("SELECT MAX(period) FROM ent_activity_data"));
    }
}
