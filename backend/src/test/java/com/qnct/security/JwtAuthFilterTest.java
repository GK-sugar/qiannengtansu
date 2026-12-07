package com.qnct.security;

import com.qnct.service.PermissionService;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtAuthFilterTest {

    private static final String TOKEN = "signed-token";
    private static final long USER_ID = 10L;

    @Mock
    private JwtUtil jwtUtil;
    @Mock
    private PermissionService permissions;
    @Mock
    private JdbcTemplate jdbc;

    private JwtAuthFilter filter;

    @BeforeEach
    void setUp() {
        filter = new JwtAuthFilter(jwtUtil, permissions, jdbc);
        lenient().when(permissions.userPerms(any())).thenReturn(
                new PermissionService.UserPerms(Set.of(), List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void validTokenWithMatchingVersionSetsAuthentication() throws Exception {
        when(jwtUtil.valid(TOKEN)).thenReturn(true);
        when(jwtUtil.parse(TOKEN)).thenReturn(claims(3));
        when(jdbc.queryForList(contains("FROM sys_user"), eq(USER_ID)))
                .thenReturn(List.of(Map.of("status", "ENABLED", "token_version", 3)));
        MockHttpServletRequest request = request();
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertNotNull(chain.getRequest());
    }

    @Test
    void versionMismatchRejectsOldToken() throws Exception {
        when(jwtUtil.valid(TOKEN)).thenReturn(true);
        when(jwtUtil.parse(TOKEN)).thenReturn(claims(2));
        when(jdbc.queryForList(contains("FROM sys_user"), eq(USER_ID)))
                .thenReturn(List.of(Map.of("status", "ENABLED", "token_version", 3)));
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request(), response, chain);

        assertEquals(401, response.getStatus());
        assertNull(chain.getRequest());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void disabledUserRejectsToken() throws Exception {
        when(jwtUtil.valid(TOKEN)).thenReturn(true);
        when(jwtUtil.parse(TOKEN)).thenReturn(claims(3));
        when(jdbc.queryForList(contains("FROM sys_user"), eq(USER_ID)))
                .thenReturn(List.of(Map.of("status", "DISABLED", "token_version", 3)));
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request(), response, chain);

        assertEquals(401, response.getStatus());
        assertNull(chain.getRequest());
    }

    private MockHttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/auth/me");
        request.addHeader("Authorization", "Bearer " + TOKEN);
        return request;
    }

    private Claims claims(int tokenVersion) {
        JwtUtil realJwt = new JwtUtil();
        ReflectionTestUtils.setField(realJwt, "secret", "01234567890123456789012345678901");
        ReflectionTestUtils.setField(realJwt, "expireMinutes", 120L);
        String token = realJwt.issue(USER_ID, "alice", Map.of(
                "realName", "Alice",
                "roleKey", "enterprise",
                "orgId", 20L,
                "orgName", "测试企业",
                "authority", "ROLE_ENTERPRISE",
                "dataScope", "ORG",
                "tokenVersion", tokenVersion));
        return realJwt.parse(token);
    }
}
