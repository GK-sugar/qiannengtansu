package com.qnct.config;

import com.qnct.security.DataScopeContext;
import com.qnct.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RbacInterceptorTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final RbacInterceptor interceptor = new RbacInterceptor(jdbc);

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        DataScopeContext.clear();
    }

    private void login(String dataScope, Long orgId) {
        LoginUser user = new LoginUser(5L, "gov2", "执法员", "gov", orgId,
                "遵义市生态环境局", "ROLE_GOV", dataScope);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    @Test
    void regionScopeSetsCityFromOrg() throws Exception {
        login("REGION", 1002L);
        when(jdbc.queryForList(contains("SELECT city FROM sys_org"), eq(String.class), eq(1002L)))
                .thenReturn(List.of("贵阳市"));

        boolean allowed = interceptor.preHandle(
                new MockHttpServletRequest("GET", "/api/v1/gov/screen/summary"),
                new MockHttpServletResponse(), new Object());

        assertTrue(allowed);
        assertEquals("贵阳市", DataScopeContext.regionCity());
    }

    @Test
    void regionWithoutCityIsDenied() throws Exception {
        login("REGION", 1002L);
        when(jdbc.queryForList(contains("SELECT city FROM sys_org"), eq(String.class), eq(1002L)))
                .thenReturn(List.of());
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean allowed = interceptor.preHandle(
                new MockHttpServletRequest("GET", "/api/v1/gov/screen/summary"),
                response, new Object());

        assertFalse(allowed);
        assertEquals(403, response.getStatus());
        assertNull(DataScopeContext.regionCity());
    }

    @Test
    void regionLookupFailureIsDenied() throws Exception {
        login("REGION", 1002L);
        when(jdbc.queryForList(contains("SELECT city FROM sys_org"), eq(String.class), eq(1002L)))
                .thenThrow(new RuntimeException("db down"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean allowed = interceptor.preHandle(
                new MockHttpServletRequest("GET", "/api/v1/gov/screen/summary"),
                response, new Object());

        assertFalse(allowed);
        assertEquals(403, response.getStatus());
    }

    @Test
    void selfScopeDoesNotNeedCityLookup() throws Exception {
        login("SELF", 1002L);

        boolean allowed = interceptor.preHandle(
                new MockHttpServletRequest("GET", "/api/v1/gov/inspection/tasks"),
                new MockHttpServletResponse(), new Object());

        assertTrue(allowed);
        verifyNoInteractions(jdbc);
    }
}
