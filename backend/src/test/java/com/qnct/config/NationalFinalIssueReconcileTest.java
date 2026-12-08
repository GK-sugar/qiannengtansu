package com.qnct.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ISSUE-81 回归：V51 必须按申请单真实状态修正国家级终审队列，
 * 已签发 → APPROVED、已退回 → REJECTED、未到终审阶段 → 删除。
 */
class NationalFinalIssueReconcileTest {

    @Test
    void migrationReconcilesQueueWithApplicationState() throws Exception {
        String sql = Files.readString(
                Path.of("../backend/src/main/resources/db/migration/V51__national_final_issue_reconcile.sql"));

        assertTrue(sql.contains("SET n.status = 'APPROVED'"), "已签发申请应回填 APPROVED");
        assertTrue(sql.contains("AND a.status = 'ISSUED'"), "仅对申请单已签发的行回填");
        assertTrue(sql.contains("JOIN carbon_passport p"), "护照编号与令牌必须来自真实护照行");
        assertTrue(sql.contains("n.verify_token = p.verify_token"), "验真令牌应与护照一致");
        assertTrue(sql.contains("sys_hash_chain"), "链上区块号应对齐真实哈希链");

        assertTrue(sql.contains("SET n.status = 'REJECTED'"), "退回申请应改为 REJECTED");
        assertTrue(sql.contains("a.status IN ('AGENCY_REJECTED', 'GOV_REJECTED', 'REJECTED')"),
                "核查/省厅退回状态必须覆盖");

        assertTrue(sql.contains("DELETE n"), "未到国家级终审阶段的队列行应删除");
        assertTrue(sql.contains("a.status NOT IN ('PENDING_NATIONAL', 'ISSUED')"),
                "仅 PENDING_NATIONAL 与 ISSUED 允许保留在队列");
    }
}
