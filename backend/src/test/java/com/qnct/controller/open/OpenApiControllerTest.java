package com.qnct.controller.open;

import com.qnct.common.BizException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OpenApiControllerTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final OpenApiController controller = new OpenApiController(jdbc);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(String authority, Object principal) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null,
                        List.of(new SimpleGrantedAuthority(authority))));
    }

    @Test
    void nonAdminKeyCannotReadOtherOrg() {
        authenticate("ROLE_ENTERPRISE", 1001L);
        BizException e = assertThrows(BizException.class, () -> controller.latestPassports(1002L));
        assertEquals(403, e.getCode());
    }

    @Test
    void unboundKeyFailsClosed() {
        authenticate("ROLE_ENTERPRISE", "unbound");
        BizException e = assertThrows(BizException.class, () -> controller.latestPassports(1001L));
        assertEquals(403, e.getCode());
    }

    @Test
    void adminKeyCanReadAnyOrg() {
        authenticate("ROLE_ADMIN", 1L);
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());
        assertEquals(0, controller.latestPassports(1002L).getCode());
    }

    @Test
    void reportsOnlyReturnPublishedRows() {
        authenticate("ROLE_ENTERPRISE", 1001L);
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());

        controller.latestReports(1001L);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(jdbc).queryForList(sql.capture(), any(Object[].class));
        org.junit.jupiter.api.Assertions.assertTrue(sql.getValue().contains("status = 'PUBLISHED'"));
    }

    @Test
    void nonAdminKeyCannotReadOtherOrgReports() {
        authenticate("ROLE_ENTERPRISE", 1001L);

        BizException e = assertThrows(BizException.class, () -> controller.latestReports(1002L));

        assertEquals(403, e.getCode());
    }
}
