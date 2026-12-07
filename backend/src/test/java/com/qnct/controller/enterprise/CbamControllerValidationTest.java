package com.qnct.controller.enterprise;

import com.qnct.common.BizException;
import com.qnct.mapper.NatTariffRuleMapper;
import com.qnct.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class CbamControllerValidationTest {

    private static final long ORG_ID = 1001L;
    private static final long USER_ID = 4L;

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private NatTariffRuleMapper tariffMapper;

    private CbamController controller;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(USER_ID, "enterprise", "王矿长", "enterprise",
                ORG_ID, "贵州黔能矿业", "ROLE_ENTERPRISE", "ORG");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        controller = new CbamController(jdbc, tariffMapper);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void rejectsNegativeInstallationCapacity() {
        BizException error = assertThrows(BizException.class,
                () -> controller.saveInstallation(Map.of("capacity", -1)));

        assertEquals(400, error.getCode());
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void rejectsOutOfRangeLatitude() {
        BizException error = assertThrows(BizException.class,
                () -> controller.saveInstallation(Map.of("latitude", 91)));

        assertEquals(400, error.getCode());
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void rejectsNegativeDeclarationEmission() {
        BizException error = assertThrows(BizException.class, () -> controller.declare(
                Map.of("exportQty", 10, "directEmission", -1, "indirectEmission", 0)));

        assertEquals(400, error.getCode());
        verify(jdbc, never()).update(contains("INSERT INTO ent_cbam_declaration"), any(Object[].class));
    }

    @Test
    void rejectsMissingDeclarationNumbers() {
        BizException error = assertThrows(BizException.class,
                () -> controller.declare(Map.of("exportQty", 10)));

        assertEquals(400, error.getCode());
        verify(jdbc, never()).update(contains("INSERT INTO ent_cbam_declaration"), any(Object[].class));
    }
}
