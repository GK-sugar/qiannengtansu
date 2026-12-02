package com.qnct.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.entity.SysAuditLog;
import com.qnct.entity.SysAuditSnapshot;
import com.qnct.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuditLogFilterTest {

    private final AuditSnapshotRegistry registry = mock(AuditSnapshotRegistry.class);
    private final AuditLogWriter writer = mock(AuditLogWriter.class);
    private final AuditPayloadSanitizer sanitizer =
            new AuditPayloadSanitizer(new ObjectMapper(), 65536);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private AuditLogFilter filter;

    @BeforeEach
    void setUp() {
        filter = new AuditLogFilter(registry, writer, sanitizer, objectMapper, 65536, true);
        LoginUser user = new LoginUser(1L, "admin", "系统管理员", "admin", 1L, "平台", "ROLE_SUPER_ADMIN", "ALL");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void successfulRuleMatchWritesLogAndSnapshot() throws Exception {
        AuditSnapshotRule rule = AuditSnapshotRule.update("PUT", "/api/v1/admin/rbac/users/{id}/status",
                "RBAC", "UPDATE_USER_STATUS", "SYS_USER", "sys_user",
                "id,username,status", AuditSnapshotRule.IdSource.PATH, "id", "id");
        when(registry.match(any(), any(), any()))
                .thenReturn(new AuditSnapshotRegistry.MatchedRule(rule, "1"));
        when(writer.load(any(), any()))
                .thenReturn(Map.of("id", 1, "status", "ENABLED"))
                .thenReturn(Map.of("id", 1, "status", "DISABLED"));
        when(writer.changedFields(any(), any())).thenReturn(List.of("status"));

        MockHttpServletRequest request = request("PUT", "/api/v1/admin/rbac/users/1/status",
                "{\"status\":\"DISABLED\"}");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
            res.setContentType("application/json");
            res.getWriter().write("{\"code\":0,\"msg\":\"ok\",\"data\":null}");
        });

        ArgumentCaptor<SysAuditLog> logCaptor = ArgumentCaptor.forClass(SysAuditLog.class);
        ArgumentCaptor<SysAuditSnapshot> snapCaptor = ArgumentCaptor.forClass(SysAuditSnapshot.class);
        verify(writer).persist(logCaptor.capture(), snapCaptor.capture());

        SysAuditLog log = logCaptor.getValue();
        assertEquals("RBAC", log.getModule());
        assertEquals("SUCCESS", log.getResult());
        assertEquals("admin", log.getUsername());
        assertEquals(200, log.getResponseStatus());

        SysAuditSnapshot snapshot = snapCaptor.getValue();
        assertNotNull(snapshot);
        assertEquals("SYS_USER", snapshot.getResourceType());
        assertEquals("1", snapshot.getResourceKey());
        assertEquals("status", snapshot.getChangedFields());
        assertTrue(snapshot.getBeforeJson().contains("\"status\":\"ENABLED\""));
        assertTrue(snapshot.getAfterJson().contains("\"status\":\"DISABLED\""));
        assertEquals("{\"code\":0,\"msg\":\"ok\",\"data\":null}",
                response.getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    void failedResultDoesNotWriteSnapshot() throws Exception {
        AuditSnapshotRule rule = AuditSnapshotRule.update("PUT", "/api/v1/admin/rbac/users/{id}/status",
                "RBAC", "UPDATE_USER_STATUS", "SYS_USER", "sys_user",
                "id,username,status", AuditSnapshotRule.IdSource.PATH, "id", "id");
        when(registry.match(any(), any(), any()))
                .thenReturn(new AuditSnapshotRegistry.MatchedRule(rule, "1"));
        when(writer.load(any(), any())).thenReturn(Map.of("id", 1, "status", "ENABLED"));

        MockHttpServletRequest request = request("PUT", "/api/v1/admin/rbac/users/1/status",
                "{\"status\":\"BAD\"}");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
            res.setContentType("application/json");
            res.getWriter().write("{\"code\":400,\"msg\":\"bad status\",\"data\":null}");
        });

        ArgumentCaptor<SysAuditLog> logCaptor = ArgumentCaptor.forClass(SysAuditLog.class);
        verify(writer).persist(logCaptor.capture(), any());
        assertEquals("FAIL", logCaptor.getValue().getResult());
        assertEquals(400, logCaptor.getValue().getResponseStatus());
    }

    @Test
    void auditFailureDoesNotBreakBusinessResponse() throws Exception {
        when(registry.match(any(), any(), any())).thenThrow(new IllegalStateException("boom"));

        MockHttpServletRequest request = request("POST", "/api/v1/admin/dict/config", "{\"id\":1}");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
            res.setContentType("application/json");
            res.getWriter().write("{\"code\":0,\"msg\":\"ok\",\"data\":null}");
        });

        assertEquals(200, response.getStatus());
        assertEquals("{\"code\":0,\"msg\":\"ok\",\"data\":null}",
                response.getContentAsString(StandardCharsets.UTF_8));
    }

    private MockHttpServletRequest request(String method, String uri, String body) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setContentType("application/json");
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        request.setContent(bytes);
        request.setRemoteAddr("127.0.0.1");
        return request;
    }
}
