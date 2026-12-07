package com.qnct.service;

import com.qnct.common.BizException;
import com.qnct.security.LoginUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BlacklistGuardTest {

    @Mock
    private JdbcTemplate jdbc;

    @Test
    void matchesFrozenRecordByOrgIdOrName() {
        BlacklistGuard guard = new BlacklistGuard(jdbc);
        when(jdbc.queryForList(contains("FROM nat_blacklist"), eq(Integer.class),
                eq(1001L), eq("贵州黔能矿业"))).thenReturn(List.of(1));

        assertTrue(guard.isFrozen(1001L, "贵州黔能矿业"));
    }

    @Test
    void returnsFalseWhenNoFrozenRecord() {
        BlacklistGuard guard = new BlacklistGuard(jdbc);
        when(jdbc.queryForList(contains("FROM nat_blacklist"), eq(Integer.class),
                eq(1001L), eq("贵州黔能矿业"))).thenReturn(List.of());

        assertFalse(guard.isFrozen(1001L, "贵州黔能矿业"));
    }

    @Test
    void frozenEnterpriseLoginIsRejected() {
        BlacklistGuard guard = new BlacklistGuard(jdbc);
        when(jdbc.queryForList(contains("FROM nat_blacklist"), eq(Integer.class),
                eq(1001L), eq("贵州黔能矿业"))).thenReturn(List.of(1));
        LoginUser enterprise = new LoginUser(4L, "ent", "王矿长", "enterprise", 1001L,
                "贵州黔能矿业", "ROLE_ENTERPRISE", "ORG");

        BizException error = assertThrows(BizException.class, () -> guard.checkLogin(enterprise));

        assertEquals(403, error.getCode());
    }

    @Test
    void nonEnterpriseRolesAreNotBlockedByEnterpriseBlacklist() {
        BlacklistGuard guard = new BlacklistGuard(jdbc);
        LoginUser gov = new LoginUser(2L, "gov", "李处长", "gov", 1L,
                "贵州省生态环境厅", "ROLE_GOV", "ALL");

        guard.checkLogin(gov);

        verifyNoInteractions(jdbc);
    }
}
