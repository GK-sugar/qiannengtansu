package com.qnct.security;

import com.qnct.entity.SysOrg;
import com.qnct.entity.SysRole;
import com.qnct.entity.SysUser;
import com.qnct.entity.SysUserRole;
import com.qnct.mapper.SysOrgMapper;
import com.qnct.mapper.SysRoleMapper;
import com.qnct.mapper.SysUserMapper;
import com.qnct.mapper.SysUserRoleMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserDetailsServiceImplTest {

    private static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode("secret");

    @Mock
    private SysUserMapper userMapper;
    @Mock
    private SysUserRoleMapper userRoleMapper;
    @Mock
    private SysRoleMapper roleMapper;
    @Mock
    private SysOrgMapper orgMapper;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private UserDetailsServiceImpl service;

    @BeforeEach
    void setUp() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, SysUser.class);
        TableInfoHelper.initTableInfo(assistant, SysUserRole.class);
        TableInfoHelper.initTableInfo(assistant, SysRole.class);
        service = new UserDetailsServiceImpl(userMapper, userRoleMapper, roleMapper, orgMapper, passwordEncoder);
    }

    @ParameterizedTest
    @CsvSource({
            "SUPER_ADMIN,admin,ROLE_SUPER_ADMIN",
            "NATIONAL_REVIEWER,national,ROLE_NATIONAL",
            "GOV_ADMIN,gov,ROLE_GOV",
            "GOV_REVIEWER,gov,ROLE_GOV",
            "GOV_INSPECTOR,gov,ROLE_GOV",
            "AGENCY_REVIEWER,agency,ROLE_AGENCY",
            "ENT_ADMIN,enterprise,ROLE_ENTERPRISE",
            "ENT_USER,enterprise,ROLE_ENTERPRISE"
    })
    void authenticatesWithDatabaseBcryptAndMapsExactRoleCodes(String code, String roleKey, String authority) {
        SysUser user = user();
        stubLogin(user, List.of(role(101L, code, "REGION")), org("ENABLED", 0));

        LoginUser result = service.authenticate("alice", "secret");

        assertEquals(10L, result.getId());
        assertEquals("alice", result.getUsername());
        assertEquals("Alice", result.getRealName());
        assertEquals(roleKey, result.getRoleKey());
        assertEquals(authority, result.getAuthority());
        assertEquals(20L, result.getOrgId());
        assertEquals("测试组织", result.getOrgName());
        assertEquals("REGION", result.getDataScope());
        assertNull(result.getPassword());
    }

    @Test
    void loadUserByUsernameBuildsPasswordFreeLoginUserFromDatabase() {
        SysUser user = user();
        stubLogin(user, List.of(role(101L, "ENT_ADMIN", "ORG")), org("ENABLED", 0));

        UserDetails result = service.loadUserByUsername("alice");

        assertInstanceOf(LoginUser.class, result);
        assertNull(result.getPassword());
        assertEquals("enterprise", ((LoginUser) result).getRoleKey());
    }

    @Test
    void nationalRoleWinsOverGovAgencyAndEnterpriseRegardlessOfQueryOrder() {
        SysUser user = user();
        List<SysRole> roles = List.of(
                role(107L, "ENT_USER", "ORG"),
                role(105L, "AGENCY_REVIEWER", "ORG"),
                role(104L, "GOV_INSPECTOR", "SELF"),
                role(102L, "NATIONAL_REVIEWER", "ALL"));
        stubLogin(user, roles, org("ENABLED", 0), true);

        LoginUser result = service.authenticate("alice", "secret");

        assertEquals("national", result.getRoleKey());
        assertEquals("ROLE_NATIONAL", result.getAuthority());
        assertEquals("ALL", result.getDataScope());
    }

    @Test
    void superAdminHasHighestPriority() {
        SysUser user = user();
        List<SysRole> roles = List.of(
                role(107L, "ENT_USER", "ORG"),
                role(102L, "NATIONAL_REVIEWER", "REGION"),
                role(101L, "SUPER_ADMIN", "ALL"));
        stubLogin(user, roles, org("ENABLED", 0), true);

        LoginUser result = service.authenticate("alice", "secret");

        assertEquals("admin", result.getRoleKey());
        assertEquals("ROLE_SUPER_ADMIN", result.getAuthority());
    }

    @Test
    void govRoleWinsOverAgencyAndEnterprise() {
        SysUser user = user();
        List<SysRole> roles = List.of(
                role(107L, "ENT_USER", "ORG"),
                role(105L, "AGENCY_REVIEWER", "ORG"),
                role(103L, "GOV_REVIEWER", "REGION"));
        stubLogin(user, roles, org("ENABLED", 0), true);

        LoginUser result = service.authenticate("alice", "secret");

        assertEquals("gov", result.getRoleKey());
        assertEquals("REGION", result.getDataScope());
    }

    @Test
    void entUserUsesOrgDataScope() {
        SysUser user = user();
        stubLogin(user, List.of(role(107L, "ENT_USER", "ORG")), org("ENABLED", 0));

        LoginUser result = service.authenticate("alice", "secret");

        assertEquals("enterprise", result.getRoleKey());
        assertEquals("ORG", result.getDataScope());
    }

    @Test
    void enterpriseAdminWinsOverEnterpriseUser() {
        SysUser user = user();
        List<SysRole> roles = List.of(
                role(107L, "ENT_USER", "ORG"),
                role(106L, "ENT_ADMIN", "ORG"));
        stubLogin(user, roles, org("ENABLED", 0), true);

        LoginUser result = service.authenticate("alice", "secret");

        assertEquals("enterprise", result.getRoleKey());
        assertEquals("ORG", result.getDataScope());
    }

    @Test
    void wrongPasswordIsRejectedBeforeRoleOrOrgLookup() {
        when(userMapper.selectOne(any())).thenReturn(user());

        assertThrows(BadCredentialsException.class, () -> service.authenticate("alice", "wrong"));

        verifyNoInteractions(userRoleMapper, roleMapper, orgMapper);
    }

    @Test
    void missingDisabledAndDeletedUsersAreRejected() {
        SysUser disabled = user();
        disabled.setStatus("DISABLED");
        SysUser deleted = user();
        deleted.setDeleted(1);
        when(userMapper.selectOne(any())).thenReturn(null, disabled, deleted);

        assertThrows(BadCredentialsException.class, () -> service.authenticate("missing", "secret"));
        assertThrows(BadCredentialsException.class, () -> service.authenticate("disabled", "secret"));
        assertThrows(BadCredentialsException.class, () -> service.authenticate("deleted", "secret"));
    }

    @Test
    void userWithoutRoleBindingIsRejected() {
        when(userMapper.selectOne(any())).thenReturn(user());
        when(userRoleMapper.selectList(any())).thenReturn(List.of());

        assertThrows(BadCredentialsException.class, () -> service.authenticate("alice", "secret"));

        verifyNoInteractions(roleMapper, orgMapper);
    }

    @Test
    void missingRoleRecordIsRejected() {
        when(userMapper.selectOne(any())).thenReturn(user());
        when(userRoleMapper.selectList(any())).thenReturn(List.of(link(101L)));
        when(roleMapper.selectBatchIds(anyCollection())).thenReturn(List.of());

        assertThrows(BadCredentialsException.class, () -> service.authenticate("alice", "secret"));
    }

    @Test
    void disabledOrDeletedRoleIsRejected() {
        SysUser user = user();
        SysRole disabled = role(101L, "ENT_ADMIN", "ORG");
        disabled.setStatus("DISABLED");
        SysRole deleted = role(101L, "ENT_ADMIN", "ORG");
        deleted.setDeleted(1);
        when(userMapper.selectOne(any())).thenReturn(user);
        when(userRoleMapper.selectList(any())).thenReturn(List.of(link(101L)));
        when(roleMapper.selectBatchIds(anyCollection())).thenReturn(List.of(disabled), List.of(deleted));

        assertThrows(BadCredentialsException.class, () -> service.authenticate("alice", "secret"));
        assertThrows(BadCredentialsException.class, () -> service.authenticate("alice", "secret"));
    }

    @Test
    void unknownRoleCodeIsRejected() {
        when(userMapper.selectOne(any())).thenReturn(user());
        when(userRoleMapper.selectList(any())).thenReturn(List.of(link(101L)));
        when(roleMapper.selectBatchIds(anyCollection())).thenReturn(List.of(role(101L, "CUSTOM_ROLE", "SELF")));

        assertThrows(BadCredentialsException.class, () -> service.authenticate("alice", "secret"));
    }

    @Test
    void missingDisabledAndDeletedOrganizationsAreRejected() {
        SysUser user = user();
        List<SysRole> roles = List.of(role(101L, "ENT_ADMIN", "ORG"));
        stubLogin(user, roles, null);
        assertThrows(BadCredentialsException.class, () -> service.authenticate("alice", "secret"));

        stubLogin(user, roles, org("DISABLED", 0));
        assertThrows(BadCredentialsException.class, () -> service.authenticate("alice", "secret"));

        stubLogin(user, roles, org("ENABLED", 1));
        assertThrows(BadCredentialsException.class, () -> service.authenticate("alice", "secret"));
    }

    @Test
    void userDatabaseFailureIsNotConvertedToAuthenticationFailure() {
        DataAccessResourceFailureException failure = new DataAccessResourceFailureException("database unavailable");
        when(userMapper.selectOne(any())).thenThrow(failure);

        assertSame(failure, assertThrows(DataAccessResourceFailureException.class,
                () -> service.authenticate("alice", "secret")));
    }

    @Test
    void roleDatabaseFailurePropagates() {
        DataAccessResourceFailureException failure = new DataAccessResourceFailureException("role query failed");
        when(userMapper.selectOne(any())).thenReturn(user());
        when(userRoleMapper.selectList(any())).thenReturn(List.of(link(101L)));
        when(roleMapper.selectBatchIds(anyCollection())).thenThrow(failure);

        assertSame(failure, assertThrows(DataAccessResourceFailureException.class,
                () -> service.authenticate("alice", "secret")));
    }

    @Test
    void resetPasswordEncodesAndUpdatesSysUser() {
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        UserDetailsServiceImpl resettingService = new UserDetailsServiceImpl(
                userMapper, userRoleMapper, roleMapper, orgMapper, encoder);
        when(userMapper.selectOne(any())).thenReturn(user());
        when(encoder.encode("new-secret")).thenReturn("encoded-bcrypt");
        when(userMapper.update(isNull(), any())).thenReturn(1);

        resettingService.resetPassword("alice", "new-secret");

        verify(encoder).encode("new-secret");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaUpdateWrapper<SysUser>> captor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(userMapper).update(isNull(), captor.capture());
        assertTrue(captor.getValue().getSqlSet().startsWith("password="));
        assertTrue(captor.getValue().getSqlSet().contains("token_version = token_version + 1"));
        assertTrue(captor.getValue().getParamNameValuePairs().containsValue("encoded-bcrypt"));
    }

    @Test
    void resetPasswordRejectsMissingUserWithoutEncoding() {
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        UserDetailsServiceImpl resettingService = new UserDetailsServiceImpl(
                userMapper, userRoleMapper, roleMapper, orgMapper, encoder);
        when(userMapper.selectOne(any())).thenReturn(null);

        assertThrows(UsernameNotFoundException.class, () -> resettingService.resetPassword("missing", "new-secret"));

        verifyNoInteractions(encoder);
    }

    private void stubLogin(SysUser user, List<SysRole> roles, SysOrg org) {
        stubLogin(user, roles.stream().map(role -> link(role.getId())).toList(), roles, org, false);
    }

    private void stubLogin(SysUser user, List<SysRole> roles, SysOrg org, boolean reverseRoleQueryResult) {
        stubLogin(user, roles.stream().map(role -> link(role.getId())).toList(), roles, org, reverseRoleQueryResult);
    }

    private void stubLogin(SysUser user, List<SysUserRole> links, List<SysRole> roles, SysOrg org) {
        stubLogin(user, links, roles, org, false);
    }

    private void stubLogin(SysUser user, List<SysUserRole> links, List<SysRole> roles,
                           SysOrg org, boolean reverseRoleQueryResult) {
        when(userMapper.selectOne(any())).thenReturn(user);
        when(userRoleMapper.selectList(any())).thenReturn(links);
        List<SysRole> queryResult = roles;
        if (reverseRoleQueryResult) {
            queryResult = new ArrayList<>(roles);
            Collections.reverse(queryResult);
        }
        when(roleMapper.selectBatchIds(anyCollection())).thenReturn(queryResult);
        when(orgMapper.selectById(user.getOrgId())).thenReturn(org);
    }

    private SysUser user() {
        SysUser user = new SysUser();
        user.setId(10L);
        user.setOrgId(20L);
        user.setUsername("alice");
        user.setPassword(PASSWORD_HASH);
        user.setRealName("Alice");
        user.setStatus("ENABLED");
        user.setDeleted(0);
        return user;
    }

    private SysRole role(Long id, String code, String dataScope) {
        SysRole role = new SysRole();
        role.setId(id);
        role.setRoleCode(code);
        role.setRoleName(code);
        role.setDataScope(dataScope);
        role.setStatus("ENABLED");
        role.setDeleted(0);
        return role;
    }

    private SysUserRole link(Long roleId) {
        SysUserRole link = new SysUserRole();
        link.setUserId(10L);
        link.setRoleId(roleId);
        return link;
    }

    private SysOrg org(String status, int deleted) {
        SysOrg org = new SysOrg();
        org.setId(20L);
        org.setName("测试组织");
        org.setStatus(status);
        org.setDeleted(deleted);
        return org;
    }

}
