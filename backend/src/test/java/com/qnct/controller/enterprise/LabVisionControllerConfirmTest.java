package com.qnct.controller.enterprise;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.common.Result;
import com.qnct.security.LoginUser;
import com.qnct.service.McoalComplianceService;
import com.qnct.service.StorageGateway;
import com.qnct.service.VisionGateway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LabVisionControllerConfirmTest {

    private static final long ORG_ID = 1001L;
    private static final long USER_ID = 4L;
    private static final String REPORT_NO = "HN-2026-0001";

    @Mock
    private VisionGateway vision;
    @Mock
    private StorageGateway storage;
    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private McoalComplianceService coalService;

    private LabVisionController controller;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(USER_ID, "enterprise", "王矿长", "enterprise",
                ORG_ID, "贵州黔能矿业", "ROLE_ENTERPRISE", "SELF");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        controller = new LabVisionController(vision, storage, jdbc, new ObjectMapper(), coalService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void duplicateConfirmReturnsExistingReportWithoutInserting() {
        when(jdbc.queryForList(contains("FROM lab_report"), eq(ORG_ID), eq(REPORT_NO)))
                .thenReturn(List.of(Map.of("id", 4026L)));

        Result<Map<String, Object>> result = controller.confirm(body());

        assertEquals(0, result.getCode());
        assertEquals(true, result.getData().get("confirmed"));
        assertEquals(true, result.getData().get("already"));
        assertEquals(4026L, result.getData().get("reportId"));
        verify(jdbc, never()).update(any(PreparedStatementCreator.class), any(KeyHolder.class));
        verify(jdbc, never()).update(contains("INSERT INTO lab_report_item"), any(), any(), any(), any(), any());
    }

    @Test
    void firstConfirmWritesReportAndSyncsActivity() {
        when(jdbc.update(any(PreparedStatementCreator.class), any(KeyHolder.class))).thenAnswer(invocation -> {
            KeyHolder keyHolder = invocation.getArgument(1);
            ((GeneratedKeyHolder) keyHolder).getKeyList().add(Map.<String, Object>of("GENERATED_KEY", 5001L));
            return 1;
        });

        Result<Map<String, Object>> result = controller.confirm(body());

        assertEquals(0, result.getCode());
        assertEquals(true, result.getData().get("confirmed"));
        assertEquals(5001L, result.getData().get("reportId"));
        assertEquals(true, result.getData().get("syncedToActivity"));
        verify(jdbc).update(contains("INSERT INTO lab_report_item"), any(), any(), any(), any(), any());
    }

    @Test
    void coalCheckRejectsOtherOrgReport() {
        when(jdbc.queryForList(contains("FROM lab_report"), eq(Long.class), eq(4026L)))
                .thenReturn(List.of(2002L));

        Result<Map<String, Object>> result = controller.coalCheck(4026L);

        assertEquals(403, result.getCode());
        verify(coalService, never()).check(any());
    }

    @Test
    void coalCheckRejectsMissingReport() {
        when(jdbc.queryForList(contains("FROM lab_report"), eq(Long.class), eq(4026L)))
                .thenReturn(List.of());

        Result<Map<String, Object>> result = controller.coalCheck(4026L);

        assertEquals(404, result.getCode());
        verify(coalService, never()).check(any());
    }

    private Map<String, Object> body() {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("reportNo", REPORT_NO);
        fields.put("coalType", "原煤");
        fields.put("ncv", "20.5");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("reportNo", REPORT_NO);
        body.put("fields", fields);
        return body;
    }
}
