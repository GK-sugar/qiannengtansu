package com.qnct.config;

import com.qnct.security.LoginUser;
import com.qnct.service.BlacklistGuard;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BlacklistInterceptorTest {

    private final BlacklistGuard guard = mock(BlacklistGuard.class);
    private final BlacklistInterceptor interceptor = new BlacklistInterceptor(guard);

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void loginEnterprise() {
        LoginUser user = new LoginUser(4L, "ent", "王矿长", "enterprise", 1001L,
                "贵州黔能矿业", "ROLE_ENTERPRISE", "ORG");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    @Test
    void frozenEnterpriseWriteIsDenied() throws Exception {
        loginEnterprise();
        when(guard.isFrozen(1001L, "贵州黔能矿业")).thenReturn(true);
        MockHttpServletRequest request = new MockHttpServletRequest(
                "POST", "/api/v1/enterprise/energy-data/save");
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean allowed = interceptor.preHandle(request, response, new Object());

        assertFalse(allowed);
        assertEquals(403, response.getStatus());
    }

    @Test
    void readRequestsAreStillAllowed() throws Exception {
        loginEnterprise();
        MockHttpServletRequest request = new MockHttpServletRequest(
                "GET", "/api/v1/enterprise/energy-data/list");

        boolean allowed = interceptor.preHandle(
                request, new MockHttpServletResponse(), new Object());

        assertTrue(allowed);
        verifyNoInteractions(guard);
    }

    @Test
    void nonEnterpriseRolesAreNotBlocked() throws Exception {
        LoginUser user = new LoginUser(2L, "gov", "李处长", "gov", 1L,
                "贵州省生态环境厅", "ROLE_GOV", "ALL");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));

        boolean allowed = interceptor.preHandle(new MockHttpServletRequest(
                "POST", "/api/v1/gov/review/GS-1/pass"), new MockHttpServletResponse(), new Object());

        assertTrue(allowed);
        verifyNoInteractions(guard);
    }

    @Test
    void releasedEnterpriseCanWriteAgain() throws Exception {
        loginEnterprise();
        when(guard.isFrozen(1001L, "贵州黔能矿业")).thenReturn(false);

        boolean allowed = interceptor.preHandle(new MockHttpServletRequest(
                "POST", "/api/v1/enterprise/energy-data/save"),
                new MockHttpServletResponse(), new Object());

        assertTrue(allowed);
    }
}
