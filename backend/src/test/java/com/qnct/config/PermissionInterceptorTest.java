package com.qnct.config;

import com.qnct.security.LoginUser;
import com.qnct.service.PermissionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PermissionInterceptorTest {

    private final PermissionService permissions = mock(PermissionService.class);
    private final PermissionInterceptor interceptor = new PermissionInterceptor(permissions);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(String... authorities) {
        LoginUser user = new LoginUser(1L, "u", "User", "enterprise", 1001L, "企业", "ROLE_ENTERPRISE", "ORG");
        List<GrantedAuthority> list = new ArrayList<>();
        for (String authority : authorities) list.add(new SimpleGrantedAuthority(authority));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, list));
        lenient().when(permissions.apiRulesOrThrow()).thenReturn(List.of(
                new PermissionService.ApiRule("api:ent:supply", "/api/v1/enterprise/supply/**")));
    }

    private MockHttpServletRequest request() {
        return new MockHttpServletRequest("GET", "/api/v1/enterprise/supply/list");
    }

    @Test
    void deniesWhenApiPermissionMissing() throws Exception {
        authenticate("ROLE_ENTERPRISE");
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(request(), response, new Object()));
        assertEquals(403, response.getStatus());
    }

    @Test
    void allowsWhenApiPermissionPresent() throws Exception {
        authenticate("ROLE_ENTERPRISE", "PERM_api:ent:supply");
        assertTrue(interceptor.preHandle(request(), new MockHttpServletResponse(), new Object()));
    }

    @Test
    void superAdminBypassesApiPermission() throws Exception {
        authenticate("ROLE_SUPER_ADMIN");
        assertTrue(interceptor.preHandle(request(), new MockHttpServletResponse(), new Object()));
    }

    @Test
    void failsClosedWhenPermissionRulesCannotLoad() throws Exception {
        authenticate("ROLE_ENTERPRISE");
        when(permissions.apiRulesOrThrow()).thenThrow(new RuntimeException("db down"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request(), response, new Object()));
        assertEquals(503, response.getStatus());
    }
}
