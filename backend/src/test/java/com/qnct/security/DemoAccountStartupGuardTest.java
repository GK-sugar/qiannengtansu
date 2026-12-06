package com.qnct.security;

import com.qnct.entity.SysUser;
import com.qnct.mapper.SysUserMapper;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DemoAccountStartupGuardTest {

    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder();
    private final DemoAccountStartupGuard guard = new DemoAccountStartupGuard(userMapper, encoder);

    @Test
    void refusesToStartWhenPublishedDefaultPasswordIsActive() {
        when(userMapper.selectList(any())).thenReturn(List.of(user("enterprise", "ent888")));

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> guard.run(null));

        assertTrue(error.getMessage().contains("enterprise"));
        assertFalse(error.getMessage().contains("ent888"), "异常信息不能回显默认口令");
    }

    @Test
    void startsWhenDemoPasswordHasBeenChanged() {
        when(userMapper.selectList(any())).thenReturn(List.of(user("enterprise", "N3w-Strong-Pass")));

        assertDoesNotThrow(() -> guard.run(null));
    }

    @Test
    void startsWhenDemoAccountsAreNotReturnedAsEnabled() {
        when(userMapper.selectList(any())).thenReturn(List.of());

        assertDoesNotThrow(() -> guard.run(null));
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
