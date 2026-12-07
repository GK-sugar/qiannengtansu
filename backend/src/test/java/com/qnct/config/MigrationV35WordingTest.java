package com.qnct.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ISSUE-66 回归：V35 在 V23 扩链后应跳过且不再告警误导，由 V44 兜底。 */
class MigrationV35WordingTest {

    @Test
    void v35SkipsQuietlyWhenChainExtendedByV23() throws Exception {
        String source = Files.readString(Path.of("src/main/java/db/migration/V35__RepairDemoChain.java"));

        assertTrue(source.contains("V44__RepairChainSalt"));
        assertTrue(source.contains("由 V44 统一按运行时盐修复"));
        assertFalse(source.contains("log.warn(\"[V35] 跳过种子链修复"));
    }
}
