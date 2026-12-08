package com.qnct.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ISSUE-94 回归：政策文号、CBAM 2025/2083、Scope 3 类别与贵州电网因子。 */
class LegalCitationFixV54Test {

    private static final Path MIGRATION = Path.of(
            "src/main/resources/db/migration/V54__legal_citation_and_grid_factor_fix.sql");

    @Test
    void policyNumbersAndCbamTimelineAreCorrect() throws Exception {
        String sql = Files.readString(MIGRATION);

        for (String expected : List.of(
                "环气候〔2025〕23号", "环气候〔2024〕30号",
                "生态环境部、市场监管总局令第31号", "发改环资〔2022〕622号",
                "Regulation (EU) 2025/2083", "2025-10-20",
                "2023-09-16", "2026-03-31", "2027-09-30")) {
            assertTrue(sql.contains(expected), "缺少修正项：" + expected);
        }
        assertTrue(sql.contains("DELETE FROM `compliance_calendar` WHERE `title` = 'CBAM 过渡期季度报告'"));
    }

    @Test
    void scope3CategoriesAndGuizhouFactorAreCorrect() throws Exception {
        String sql = Files.readString(MIGRATION);

        assertTrue(sql.contains("GHG Protocol Scope 3 Standard 类别1"));
        assertTrue(sql.contains("GHG Protocol Scope 3 Standard 类别3"));
        assertTrue(sql.contains("ALTER TABLE `sc_scope3_rule`"));
        assertTrue(sql.contains("0.4989"));
        assertTrue(sql.contains("公告2024年第33号"));
        assertTrue(sql.contains("WHERE `id` = 6019"));
        assertFalse(sql.contains("factor_value` = 0.5703"));
        assertFalse(sql.contains("`id` = 6001"));
    }
}
