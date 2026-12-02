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
                "POST", "/api/v1/enterprise/rectify/submit", Map.of("issueNo", "ZG-1"));

        assertNotNull(matched);
        assertEquals(AuditSnapshotRule.SnapshotMode.CREATE, matched.rule().mode());
        assertNull(matched.resourceKey());
    }

    @Test
    void ignoresReadRequests() {
        assertNull(registry.match("GET", "/api/v1/admin/rbac/users/5/status", null));
    }
}
