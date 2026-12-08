package com.qnct.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** ISSUE-95 回归：政策库剩余文号/日期必须与官方文件一致。 */
class PolicyCitationAuditV55Test {

    @Test
    void v55CorrectsRemainingPolicyCitations() throws Exception {
        String sql = Files.readString(Path.of(
                "src/main/resources/db/migration/V55__policy_citation_audit_fix.sql"));

        assertTrue(sql.contains("环办气候函〔2022〕485号"));
        assertTrue(sql.contains("环办气候函〔2026〕237号"));
        assertTrue(sql.contains("生态环境部公告2021年第21号"));
        assertTrue(sql.contains("2021-05-14"));
        assertTrue(sql.contains("2023-05-16"));
        assertTrue(sql.contains("2023-05-17"));
        assertTrue(sql.contains("2023-09-15"));
    }
}
