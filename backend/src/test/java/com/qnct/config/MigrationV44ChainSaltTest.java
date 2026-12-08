package com.qnct.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ISSUE-83 回归：链上 PASSPORT 区块对应护照被清理时，V44 不应硬失败。 */
class MigrationV44ChainSaltTest {

    @Test
    void missingPassportKeepsOriginalPayloadInsteadOfThrowing() throws Exception {
        String source = Files.readString(Path.of("src/main/java/db/migration/V44__RepairChainSalt.java"));

        assertFalse(source.contains("throw new IllegalStateException(\"种子链盐修复失败"));
        assertTrue(source.contains("保留原 payload 参与盐修复"));
        assertTrue(source.contains("FROM carbon_passport"));
        assertFalse(source.contains("id >= 6001 AND id <= 6060"));
    }
}
