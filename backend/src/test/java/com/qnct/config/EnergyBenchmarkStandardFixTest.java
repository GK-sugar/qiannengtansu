package com.qnct.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ISSUE-93 回归：能效对标标准号必须指向现行国标，且不得残留错位标准号。 */
class EnergyBenchmarkStandardFixTest {

    private static final Path MIGRATION = Path.of(
            "src/main/resources/db/migration/V53__energy_benchmark_standard_fix.sql");

    @Test
    void migrationUsesCurrentStandardsAndCorrectMetrics() throws Exception {
        String sql = Files.readString(MIGRATION);

        for (String code : List.of(
                "GB 29445-2025", "GB 21342-2025", "GB 21346-2022", "GB 21256-2025",
                "GB 16780-2021", "GB 21258-2024", "GB 21344-2023")) {
            assertTrue(sql.contains(code), "缺少现行标准号：" + code);
        }
        for (String stale : List.of(
                "GB 21250", "GB 21255", "GB 21253", "GB 2589", "GB 31733",
                "GB 29436", "GB 32107", "GB 21346-2024")) {
            assertFalse(sql.contains(stale), "不得再引用错位/废止标准：" + stale);
        }
        assertTrue(sql.contains("铝液交流电耗"), "电解铝应按 GB 21346 的铝液交流电耗口径");
        assertTrue(sql.contains("转炉工序单位产品能耗"), "粗钢应按 GB 21256 的工序能耗口径");
        assertTrue(sql.contains("upper_warning` = -5.0"), "转炉负值指标阈值应按劣化方向设置");
        assertTrue(sql.contains("DELETE FROM `energy_benchmark`"), "NCM 前驱体无现行标准应删除");
    }
}
