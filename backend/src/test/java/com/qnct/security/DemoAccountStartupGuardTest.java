package com.qnct.security;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.qnct.entity.SysUser;
import com.qnct.mapper.SysUserMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DemoAccountStartupGuardTest {

    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder();
    private final DemoAccountStartupGuard guard = new DemoAccountStartupGuard(userMapper, encoder);

    @BeforeEach
    void setUp() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, SysUser.class);
    }

    @Test
    void disablesPublishedDefaultAccountsInsteadOfRefusingStartup() {
        when(userMapper.selectList(any())).thenReturn(List.of(user("enterprise", "ent888")));
        when(userMapper.update(isNull(), any())).thenReturn(1);

        assertDoesNotThrow(() -> guard.run(null));

        verify(userMapper).update(isNull(), any());
    }

    @Test
    void failsStartupWhenDefaultAccountCannotBeDisabled() {
        when(userMapper.selectList(any())).thenReturn(List.of(user("enterprise", "ent888")));
        when(userMapper.update(isNull(), any())).thenReturn(0);

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> guard.run(null));

        assertTrue(error.getMessage().contains("enterprise"));
    }

    @Test
    void startsWhenDemoPasswordHasBeenChanged() {
        when(userMapper.selectList(any())).thenReturn(List.of(user("enterprise", "N3w-Strong-Pass")));

        assertDoesNotThrow(() -> guard.run(null));

        verify(userMapper, never()).update(isNull(), any());
    }

    @Test
    void startsWhenDemoAccountsAreNotReturnedAsEnabled() {
        when(userMapper.selectList(any())).thenReturn(List.of());

        assertDoesNotThrow(() -> guard.run(null));

        verify(userMapper, never()).update(isNull(), any());
    }

    @Test
    void bootstrapPasswordInitializesSuperadminInsteadOfDisabling() {
        when(userMapper.selectList(any())).thenReturn(List.of(user("superadmin", "admin888")));
        when(userMapper.update(isNull(), any())).thenReturn(1);
        ReflectionTestUtils.setField(guard, "bootstrapPassword", "Strong-Bootstrap-2026!");

        assertDoesNotThrow(() -> guard.run(null));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaUpdateWrapper<SysUser>> captor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(userMapper).update(isNull(), captor.capture());
        assertTrue(captor.getValue().getSqlSet().contains("password="));
        assertFalse(captor.getValue().getSqlSet().contains("status="));
    }

    @Test
    void weakBootstrapPasswordStillDisablesSuperadmin() {
        when(userMapper.selectList(any())).thenReturn(List.of(user("superadmin", "admin888")));
        when(userMapper.update(isNull(), any())).thenReturn(1);
        ReflectionTestUtils.setField(guard, "bootstrapPassword", "short");

        assertDoesNotThrow(() -> guard.run(null));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaUpdateWrapper<SysUser>> captor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(userMapper).update(isNull(), captor.capture());
        assertTrue(captor.getValue().getSqlSet().contains("status="));
    }

    private SysUser user(String username, String rawPassword) {
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(encoder.encode(rawPassword));
        user.setStatus("ENABLED");
        user.setDeleted(0);
        return user;
    }
}
