package com.qnct.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ISSUE-47 回归：README 数字与迁移版本不得回退到陈旧值。
 */
class ReadmeConsistencyTest {

    @Test
    void readmeDoesNotCarryStaleCountsOrMigrationVersion() throws Exception {
        String readme = Files.readString(Path.of("../README.md"));

        assertFalse(readme.contains("32 个测试类（134 用例）"));
        assertFalse(readme.contains("32 类 134 用例"));
        assertFalse(readme.contains("V1~V31"));
        assertFalse(readme.contains("70 张业务表"));
        assertFalse(readme.contains("V1→V31"));
        assertFalse(readme.contains("49 个控制器、172 个接口"));
        assertFalse(readme.contains("V1~V49"));
        assertFalse(readme.contains("V1→V49"));
        assertTrue(readme.contains("V1→V50"));
        assertTrue(readme.contains("V1~V50"));
    }
}
