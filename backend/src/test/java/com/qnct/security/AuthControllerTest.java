package com.qnct.security;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.controller.AuthController;
import com.qnct.dto.LoginRequest;
import com.qnct.dto.LoginResponse;
import com.qnct.service.BlacklistGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private UserDetailsServiceImpl users;
    @Mock
    private JwtUtil jwtUtil;
    @Mock
    private com.qnct.service.PermissionService permissions;
    @Mock
    private BlacklistGuard blacklist;

    private AuthController controller;

    @BeforeEach
    void setUp() {
        controller = new AuthController(users, jwtUtil, permissions, blacklist);
        lenient().when(permissions.userPerms(any())).thenReturn(
                new com.qnct.service.PermissionService.UserPerms(java.util.Set.of(), java.util.List.of()));
    }

    @Test
    void loginUsesAuthenticateAndIssuesExistingJwtProtocol() {
        LoginUser user = new LoginUser(10L, "alice", "Alice", "enterprise", 20L,
                "测试企业", "ROLE_ENTERPRISE", "ORG");
        when(users.authenticate("alice", "secret")).thenReturn(user);
        when(jwtUtil.issue(eq(10L), eq("alice"), anyMap())).thenReturn("signed-jwt");

        Result<LoginResponse> result = controller.login(new LoginRequest("alice", "secret"));

        assertEquals(0, result.getCode());
        assertEquals("signed-jwt", result.getData().token());
        assertEquals("enterprise", result.getData().user().roleKey());
        assertEquals("/enterprise/dashboard", result.getData().user().homePath());
        verify(users).authenticate("alice", "secret");
        verify(jwtUtil).issue(eq(10L), eq("alice"), argThat(claims ->
                "ROLE_ENTERPRISE".equals(claims.get("authority"))
                        && Long.valueOf(20L).equals(claims.get("orgId"))
                        && "测试企业".equals(claims.get("orgName"))));
    }

    @Test
    void frozenEnterpriseLoginIsRejected() {
        LoginUser user = new LoginUser(10L, "alice", "Alice", "enterprise", 20L,
                "测试企业", "ROLE_ENTERPRISE", "ORG");
        when(users.authenticate("alice", "secret")).thenReturn(user);
        doThrow(new BizException(403, "企业已被列入黑名单并冻结")).when(blacklist).checkLogin(user);

        BizException failure = assertThrows(BizException.class,
                () -> controller.login(new LoginRequest("alice", "secret")));

        assertEquals(403, failure.getCode());
        verifyNoInteractions(jwtUtil);
    }

    @Test
    void badCredentialsBecome401() {
        when(users.authenticate("alice", "wrong")).thenThrow(new BadCredentialsException("bad credentials"));

        BizException failure = assertThrows(BizException.class,
                () -> controller.login(new LoginRequest("alice", "wrong")));

        assertEquals(401, failure.getCode());
        verifyNoInteractions(jwtUtil);
    }

    @Test
    void missingUserBecomes401() {
        when(users.authenticate("missing", "secret")).thenThrow(new UsernameNotFoundException("missing"));

        BizException failure = assertThrows(BizException.class,
                () -> controller.login(new LoginRequest("missing", "secret")));

        assertEquals(401, failure.getCode());
        verifyNoInteractions(jwtUtil);
    }

    @Test
    void databaseFailureIsNotDisguisedAs401() {
        DataAccessResourceFailureException failure = new DataAccessResourceFailureException("database unavailable");
        when(users.authenticate("alice", "secret")).thenThrow(failure);

        assertSame(failure, assertThrows(DataAccessResourceFailureException.class,
                () -> controller.login(new LoginRequest("alice", "secret"))));

        verifyNoInteractions(jwtUtil);
    }
}
