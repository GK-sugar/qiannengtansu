package com.qnct.controller.enterprise;

import com.qnct.common.Result;
import com.qnct.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VamControllerSaveTest {

    private static final long ORG_ID = 1001L;
    private static final long USER_ID = 4L;

    @Mock
    private JdbcTemplate jdbc;

    private VamController controller;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(USER_ID, "enterprise", "王矿长", "enterprise",
                ORG_ID, "贵州黔能矿业", "ROLE_ENTERPRISE", "SELF");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        controller = new VamController(jdbc);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void repeatedSaveUpdatesExistingPeriodInsteadOfInserting() {
        when(jdbc.queryForList(contains("FROM ent_vam_record"), eq(ORG_ID), eq("2026-11")))
                .thenReturn(List.of(Map.of("id", 7001L)));

        Result<Map<String, Object>> result = controller.save(Map.of("period", "2026-11"));

        assertEquals(0, result.getCode());
        assertEquals(true, result.getData().get("updated"));
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(sql.capture(), any(Object[].class));
        assertTrue(sql.getValue().contains("UPDATE ent_vam_record"));
    }

    @Test
    void firstSaveInsertsWhenNoRecordForPeriod() {
        Result<Map<String, Object>> result = controller.save(Map.of("period", "2026-11"));

        assertEquals(0, result.getCode());
        assertEquals(false, result.getData().get("updated"));
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(sql.capture(), any(Object[].class));
        assertTrue(sql.getValue().contains("INSERT INTO ent_vam_record"));
    }
}
