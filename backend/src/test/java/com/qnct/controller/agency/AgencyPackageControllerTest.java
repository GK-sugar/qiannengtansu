package com.qnct.controller.agency;

import com.qnct.common.BizException;
import com.qnct.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgencyPackageControllerTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AgencyPackageController controller = new AgencyPackageController(jdbc);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void loginAgency() {
        LoginUser user = new LoginUser(1L, "agency", "核查员", "agency", 2001L,
                "贵州核查机构", "ROLE_AGENCY", "ORG");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    private void stubPackage(String status) {
        when(jdbc.queryForList(anyString(), eq("PKG-1"), eq(2001L)))
                .thenReturn(List.of(Map.of("id", 9L, "status", status)));
    }

    @Test
    void listCountsDistinctItemsWhenMultipleApplicationsSharePackage() {
        loginAgency();
        when(jdbc.query(anyString(), any(RowMapper.class), eq(2001L))).thenReturn(List.of());

        controller.list();

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), eq(2001L));
        assertTrue(sql.getValue().contains("COUNT(DISTINCT i.id)"));
    }

    @Test
    void rejectsPackageNotInReceivableStatus() {
        loginAgency();
        stubPackage("BUILT");
        BizException e = assertThrows(BizException.class, () -> controller.accept("PKG-1"));
        assertEquals(400, e.getCode());
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void acceptsSubmittedPackageAndPersists() {
        loginAgency();
        stubPackage("SUBMITTED");
        var result = controller.accept("PKG-1");
        assertEquals(true, result.getData().get("accepted"));
        assertEquals("REVIEWING", result.getData().get("status"));
        verify(jdbc, times(2)).update(anyString(), any(Object[].class));
    }

    @Test
    void reviewingPackageIsIdempotent() {
        loginAgency();
        stubPackage("REVIEWING");
        var result = controller.accept("PKG-1");
        assertEquals("REVIEWING", result.getData().get("status"));
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }
}
