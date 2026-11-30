package com.qnct.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SecurityUtilsTest {

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void allAccessorsFailClosedWithoutAuthentication() {
        assertThrows(AuthenticationCredentialsNotFoundException.class, SecurityUtils::current);
        assertThrows(AuthenticationCredentialsNotFoundException.class, SecurityUtils::userId);
        assertThrows(AuthenticationCredentialsNotFoundException.class, SecurityUtils::orgId);
        assertThrows(AuthenticationCredentialsNotFoundException.class, SecurityUtils::realName);
    }

    @Test
    void unauthenticatedTokenIsNotAccepted() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("anonymous", null));

        assertThrows(AuthenticationCredentialsNotFoundException.class, SecurityUtils::current);
    }

    @Test
    void authenticatedNonLoginPrincipalIsNotAccepted() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("anonymous", null, List.of()));

        assertThrows(AuthenticationCredentialsNotFoundException.class, SecurityUtils::userId);
    }

    @Test
    void validLoginUserIsReturnedWithoutFallback() {
        LoginUser user = new LoginUser(7L, "gov", "李处长", "gov", 1L,
                "贵州省生态环境厅", "ROLE_GOV", "REGION");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));

        assertSame(user, SecurityUtils.current());
        assertEquals(7L, SecurityUtils.userId());
        assertEquals(1L, SecurityUtils.orgId());
        assertEquals("李处长", SecurityUtils.realName());
    }

    @Test
    void missingIdentityFieldsFailClosed() {
        setUser(new LoginUser(null, "gov", "李处长", "gov", 1L,
                "贵州省生态环境厅", "ROLE_GOV", "REGION"));
        assertThrows(AuthenticationCredentialsNotFoundException.class, SecurityUtils::userId);

        setUser(new LoginUser(7L, "gov", "李处长", "gov", null,
                "贵州省生态环境厅", "ROLE_GOV", "REGION"));
        assertThrows(AuthenticationCredentialsNotFoundException.class, SecurityUtils::orgId);

        setUser(new LoginUser(7L, "gov", " ", "gov", 1L,
                "贵州省生态环境厅", "ROLE_GOV", "REGION"));
        assertThrows(AuthenticationCredentialsNotFoundException.class, SecurityUtils::realName);
    }

    private void setUser(LoginUser user) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }
}
