package com.qnct.controller.admin;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.entity.SysRole;
import com.qnct.entity.SysUser;
import com.qnct.entity.SysUserRole;
import com.qnct.mapper.SysRoleMapper;
import com.qnct.mapper.SysUserMapper;
import com.qnct.mapper.SysUserRoleMapper;
import com.qnct.security.UserDetailsServiceImpl;
import com.qnct.service.PermissionService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RbacControllerTest {

    @Mock
    private SysUserMapper userMapper;
    @Mock
    private SysRoleMapper roleMapper;
    @Mock
    private SysUserRoleMapper userRoleMapper;
    @Mock
    private UserDetailsServiceImpl userService;
    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private PermissionService permissionService;
    @Mock
    private PasswordEncoder passwordEncoder;

    private RbacController controller;

    @BeforeEach
    void setUp() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, SysUser.class);
        TableInfoHelper.initTableInfo(assistant, SysUserRole.class);
        TableInfoHelper.initTableInfo(assistant, SysRole.class);
        controller = new RbacController(userMapper, roleMapper, userRoleMapper, userService, jdbc, permissionService, passwordEncoder);
    }

    @Test
    void userListOmitsPasswordAndReturnsRoleIdsAndNames() throws Exception {
        SysUser user = user(1L, "alice");
        Page<SysUser> page = new Page<>(2, 5);
        page.setTotal(1);
        page.setRecords(List.of(user));
        when(userMapper.selectPage(any(), any())).thenReturn(page);
        when(userRoleMapper.selectList(any())).thenReturn(List.of(link(1L, 10L), link(1L, 11L)));
        when(roleMapper.selectBatchIds(anyCollection())).thenReturn(List.of(
                role(10L, "GOV_ADMIN", "省厅管理员"), role(11L, "ENT_ADMIN", "企业管理员")));

        Result<?> result = controller.users(2, 5, null);
        RbacController.UserView view = (RbacController.UserView)
                ((com.qnct.common.PageResult<?>) result.getData()).getRecords().get(0);

        assertEquals(List.of(10L, 11L), view.roleIds());
        assertEquals(List.of("省厅管理员", "企业管理员"), view.roleNames());
        String json = new ObjectMapper().writeValueAsString(view);
        assertFalse(json.contains("password"));
        assertFalse(json.contains("deleted"));
    }

    @Test
    void userListRejectsPageSizeAbove100() {
        BizException error = assertThrows(BizException.class, () -> controller.users(1, 1000, null));
        assertEquals(400, error.getCode());
        verify(userMapper, never()).selectPage(any(), any());
    }

    @Test
    void userListRejectsNonPositivePageSize() {
        BizException error = assertThrows(BizException.class, () -> controller.users(1, 0, null));
        assertEquals(400, error.getCode());
        verify(userMapper, never()).selectPage(any(), any());
    }

    @Test
    void userListDatabaseFailureDoesNotReturnDemoUsers() {
        DataAccessResourceFailureException failure = new DataAccessResourceFailureException("database unavailable");
        when(userMapper.selectPage(any(), any())).thenThrow(failure);

        assertSame(failure, assertThrows(DataAccessResourceFailureException.class,
                () -> controller.users(1, 10, null)));
    }

    @Test
    void resetPasswordDelegatesToDatabaseBackedService() {
        controller.resetPassword("alice", Map.of("password", "new-secret"));

        verify(userService).resetPassword("alice", "new-secret");
    }

    @Test
    void resetPasswordDoesNotMaskDatabaseFailureAsMissingUser() {
        DataAccessResourceFailureException failure = new DataAccessResourceFailureException("database unavailable");
        doThrow(failure).when(userService).resetPassword("alice", "new-secret");

        assertSame(failure, assertThrows(DataAccessResourceFailureException.class,
                () -> controller.resetPassword("alice", Map.of("password", "new-secret"))));
    }

    @Test
    void shortResetPasswordIsRejectedBeforeServiceCall() {
        Result<?> result = controller.resetPassword("alice", Map.of("password", "short"));

        assertEquals(400, result.getCode());
        verifyNoInteractions(userService);
    }

    @Test
    void bindRolesReplacesLinksInsideDeclaredTransaction() throws Exception {
        when(userMapper.selectById(1L)).thenReturn(user(1L, "alice"));
        when(roleMapper.selectBatchIds(anyCollection())).thenReturn(List.of(
                role(10L, "GOV_ADMIN", "省厅管理员"), role(11L, "ENT_ADMIN", "企业管理员")));
        when(userRoleMapper.delete(any())).thenReturn(2);
        when(userRoleMapper.insert(any(SysUserRole.class))).thenReturn(1);

        Result<Map<String, Object>> result = controller.bindRoles(1L, List.of(11L, 10L, 11L));

        assertEquals(0, result.getCode());
        assertEquals(List.of(11L, 10L), result.getData().get("roles"));
        verify(userRoleMapper).delete(any());
        ArgumentCaptor<SysUserRole> captor = ArgumentCaptor.forClass(SysUserRole.class);
        verify(userRoleMapper, times(2)).insert(captor.capture());
        assertEquals(List.of(11L, 10L), captor.getAllValues().stream().map(SysUserRole::getRoleId).toList());
        assertTrue(captor.getAllValues().stream().allMatch(link -> Long.valueOf(1L).equals(link.getUserId())));
        assertNotNull(RbacController.class.getMethod("bindRoles", Long.class, List.class)
                .getAnnotation(Transactional.class));
    }

    @Test
    void emptyRoleListRemovesAllBindings() {
        when(userMapper.selectById(1L)).thenReturn(user(1L, "alice"));
        when(userRoleMapper.delete(any())).thenReturn(2);

        Result<Map<String, Object>> result = controller.bindRoles(1L, List.of());

        assertEquals(0, result.getCode());
        assertEquals(List.of(), result.getData().get("roles"));
        verify(userRoleMapper).delete(any());
        verify(userRoleMapper, never()).insert(any(SysUserRole.class));
        verifyNoInteractions(roleMapper);
    }

    @Test
    void bindRolesRejectsMissingOrDisabledRolesBeforeDeletingLinks() {
        when(userMapper.selectById(1L)).thenReturn(user(1L, "alice"));
        when(roleMapper.selectBatchIds(anyCollection())).thenReturn(List.of(role(10L, "GOV_ADMIN", "省厅管理员")));

        Result<?> result = controller.bindRoles(1L, List.of(10L, 11L));

        assertEquals(400, result.getCode());
        verify(userRoleMapper, never()).delete(any());
        verify(userRoleMapper, never()).insert(any(SysUserRole.class));
    }

    @Test
    void bindRolesRejectsMissingUser() {
        when(userMapper.selectById(1L)).thenReturn(null);

        Result<?> result = controller.bindRoles(1L, List.of(10L));

        assertEquals(404, result.getCode());
        verifyNoInteractions(roleMapper, userRoleMapper);
    }

    @Test
    void statusUpdateWritesSysUserStatus() {
        when(userMapper.selectById(1L)).thenReturn(user(1L, "alice"));
        when(userMapper.update(isNull(), any())).thenReturn(1);

        Result<Map<String, Object>> result = controller.status(1L, Map.of("status", "DISABLED"));

        assertEquals(0, result.getCode());
        assertEquals("DISABLED", result.getData().get("status"));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaUpdateWrapper<SysUser>> captor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(userMapper).update(isNull(), captor.capture());
        assertTrue(captor.getValue().getSqlSet().contains("status="));
        assertTrue(captor.getValue().getSqlSet().contains("token_version = token_version + 1"));
        assertTrue(captor.getValue().getParamNameValuePairs().containsValue("DISABLED"));
    }

    @Test
    void invalidStatusIsRejectedBeforeDatabaseAccess() {
        Result<?> result = controller.status(1L, Map.of());

        assertEquals(400, result.getCode());
        verifyNoInteractions(userMapper);
    }

    @Test
    void rolesDatabaseFailureDoesNotReturnDemoRole() {
        DataAccessResourceFailureException failure = new DataAccessResourceFailureException("database unavailable");
        when(roleMapper.selectList(any())).thenThrow(failure);

        assertSame(failure, assertThrows(DataAccessResourceFailureException.class, controller::roles));
    }

    @Test
    void saveRolePermissionsPersistsExactSet() {
        when(roleMapper.selectById(7L)).thenReturn(role(7L, "ENT_USER", "企业用户"));
        when(jdbc.queryForObject(contains("COUNT(*) FROM sys_permission"), eq(Long.class),
                any(Object[].class))).thenReturn(2L);
        when(jdbc.update(contains("DELETE FROM sys_role_permission"), eq(7L))).thenReturn(1);
        when(jdbc.update(contains("INSERT INTO sys_role_permission"), eq(7L), any(Long.class))).thenReturn(1);

        Result<Map<String, Object>> result = controller.saveRolePermissions(7L, List.of(101L, 3101L));

        assertEquals(0, result.getCode());
        assertEquals(2, result.getData().get("permissionCount"));
        verify(jdbc).update(contains("DELETE FROM sys_role_permission"), eq(7L));
        verify(jdbc).update(contains("INSERT INTO sys_role_permission"), eq(7L), eq(101L));
        verify(jdbc).update(contains("INSERT INTO sys_role_permission"), eq(7L), eq(3101L));
        verify(permissionService).clearAll();
    }

    @Test
    void saveRolePermissionsRejectsInvalidPermissionIds() {
        when(roleMapper.selectById(7L)).thenReturn(role(7L, "ENT_USER", "企业用户"));
        when(jdbc.queryForObject(contains("COUNT(*) FROM sys_permission"), eq(Long.class),
                any(Object[].class))).thenReturn(1L);

        Result<Map<String, Object>> result = controller.saveRolePermissions(7L, List.of(101L, 9999L));

        assertEquals(400, result.getCode());
        verify(jdbc, never()).update(contains("DELETE FROM sys_role_permission"), eq(7L));
    }

    @Test
    void superAdminPermissionsAreImmutable() {
        when(roleMapper.selectById(1L)).thenReturn(role(1L, "SUPER_ADMIN", "超级管理员"));

        Result<Map<String, Object>> result = controller.saveRolePermissions(1L, List.of(101L));

        assertEquals(400, result.getCode());
        verify(jdbc, never()).update(contains("DELETE FROM sys_role_permission"), anyLong());
    }

    @Test
    void createUserEncodesPasswordAndBindsRoles() {
        when(passwordEncoder.encode("secret123")).thenReturn("ENC");
        when(jdbc.queryForObject(contains("FROM sys_org"), eq(Long.class), eq(55L))).thenReturn(1L);
        when(jdbc.queryForObject(contains("FROM sys_role"), eq(Long.class), any(Object[].class))).thenReturn(1L);
        when(userMapper.insert(org.mockito.ArgumentMatchers.<SysUser>any())).thenAnswer(invocation -> {
            SysUser saved = invocation.getArgument(0);
            saved.setId(900L);
            return 1;
        });

        Result<Map<String, Object>> result = controller.createUser(Map.of(
                "username", "alice", "password", "secret123", "realName", "Alice",
                "orgId", 55, "userType", "ENTERPRISE", "roleIds", List.of(6)));

        assertEquals(0, result.getCode());
        assertEquals(900L, result.getData().get("userId"));
        verify(userRoleMapper).insert(org.mockito.ArgumentMatchers.<SysUserRole>argThat(
                link -> link.getUserId() == 900L && link.getRoleId() == 6L));
    }

    @Test
    void updateUserPersistsProfileChanges() {
        when(userMapper.selectById(10L)).thenReturn(user(10L, "alice"));
        when(jdbc.queryForObject(contains("FROM sys_org"), eq(Long.class), eq(55L))).thenReturn(1L);
        when(userMapper.update(isNull(), any())).thenReturn(1);

        Result<Map<String, Object>> result = controller.updateUser(10L, Map.of(
                "realName", "Alice2", "orgId", 55, "userType", "GOV"));

        assertEquals(0, result.getCode());
        verify(userMapper).update(isNull(), any());
    }

    @Test
    void roleStatusToggleUpdatesAndClearsPermissionCache() {
        SysRole target = role(9L, "CUSTOM_ROLE", "自定义角色");
        when(roleMapper.selectById(9L)).thenReturn(target);
        when(roleMapper.update(isNull(), any())).thenReturn(1);

        Result<Map<String, Object>> result = controller.roleStatus(9L, Map.of("status", "DISABLED"));

        assertEquals(0, result.getCode());
        assertEquals("DISABLED", result.getData().get("status"));
        verify(permissionService).clearAll();
    }

    private SysUser user(Long id, String username) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setOrgId(20L);
        user.setUsername(username);
        user.setRealName("Alice");
        user.setPassword("bcrypt-hash-must-not-leak");
        user.setStatus("ENABLED");
        user.setDeleted(0);
        return user;
    }

    private SysRole role(Long id, String code, String name) {
        SysRole role = new SysRole();
        role.setId(id);
        role.setRoleCode(code);
        role.setRoleName(name);
        role.setStatus("ENABLED");
        role.setDeleted(0);
        return role;
    }

    private SysUserRole link(Long userId, Long roleId) {
        SysUserRole link = new SysUserRole();
        link.setUserId(userId);
        link.setRoleId(roleId);
        return link;
    }
}
