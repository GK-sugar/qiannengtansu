package com.qnct.audit;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class AuditSnapshotRegistryTest {

    private final AuditSnapshotRegistry registry = new AuditSnapshotRegistry();

    @Test
    void matchesPathIdRule() {
        AuditSnapshotRegistry.MatchedRule matched = registry.match(
                "PUT", "/api/v1/admin/rbac/users/5/status", Map.of("status", "DISABLED"));

        assertNotNull(matched);
        assertEquals("SYS_USER", matched.rule().resourceType());
        assertEquals("5", matched.resourceKey());
    }

    @Test
    void matchesBodyIdRule() {
        AuditSnapshotRegistry.MatchedRule matched = registry.match(
                "POST", "/api/v1/national/blacklist/freeze", Map.of("id", 12, "entName", "demo"));

        assertNotNull(matched);
        assertEquals("NAT_BLACKLIST", matched.rule().resourceType());
        assertEquals("12", matched.resourceKey());
    }

    @Test
    void matchesCreateRuleWithoutKey() {
        AuditSnapshotRegistry.MatchedRule matched = registry.match(
                "POST", "/api/v1/admin/rbac/roles", Map.of("roleName", "审核员"));

        assertNotNull(matched);
        assertEquals(AuditSnapshotRule.SnapshotMode.CREATE, matched.rule().mode());
        assertNull(matched.resourceKey());
    }

    @Test
    void rectifySubmitMatchesUpdateRuleByIssueNo() {
        AuditSnapshotRegistry.MatchedRule matched = registry.match(
                "POST", "/api/v1/enterprise/rectify/submit", Map.of("issueNo", "ZG-2026-041"));

        assertNotNull(matched);
        assertEquals(AuditSnapshotRule.SnapshotMode.UPDATE, matched.rule().mode());
        assertEquals("ent_rectify_issue", matched.rule().table());
        assertEquals("ZG-2026-041", matched.resourceKey());
    }

    @Test
    void passportSubmitSnapshotTargetsApplicationTable() {
        AuditSnapshotRegistry.MatchedRule matched = registry.match(
                "POST", "/api/v1/enterprise/passport/submit/SQ-2026-5651", null);

        assertNotNull(matched);
        assertEquals("PASSPORT_APPLICATION", matched.rule().resourceType());
        assertEquals("passport_application", matched.rule().table());
        assertEquals("application_no", matched.rule().idColumn());
        assertEquals("SQ-2026-5651", matched.resourceKey());
    }

    @Test
    void ignoresReadRequests() {
        assertNull(registry.match("GET", "/api/v1/admin/rbac/users/5/status", null));
    }
}
