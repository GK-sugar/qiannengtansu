package com.qnct.controller.gov;

import com.qnct.common.Result;
import com.qnct.entity.SysHashChain;
import com.qnct.event.BizNotificationEvent;
import com.qnct.security.DataScopeContext;
import com.qnct.security.LoginUser;
import com.qnct.service.HashChainService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** ISSUE-40：整改事项必须能由监管确认闭环，并写入哈希链。 */
@ExtendWith(MockitoExtension.class)
class GovRectifyControllerTest {

    private static final String ISSUE_NO = "ZG-2026-0001";
    private static final long ISSUE_ID = 7101L;

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private HashChainService hashChain;
    @Mock
    private ApplicationEventPublisher events;

    private GovRectifyController controller;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(2L, "gov", "李处长", "gov",
                1L, "贵州省生态环境厅", "ROLE_GOV", "ALL");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        controller = new GovRectifyController(jdbc, hashChain, events);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        DataScopeContext.clear();
    }

    private Map<String, Object> issue(String status) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", ISSUE_ID);
        row.put("org_id", 1001L);
        row.put("status", status);
        return row;
    }

    @Test
    void closeMovesRectifyingIssueToClosedAndChains() {
        DataScopeContext.set(DataScopeContext.Scope.ALL, 1L, 2L, "gov", null);
        when(jdbc.queryForList(contains("FROM ent_rectify_issue i"), eq(ISSUE_NO)))
                .thenReturn(List.of(issue("整改中")));
        when(jdbc.update(contains("SET status='CLOSED'"), eq(2L), eq("材料齐全"), eq(ISSUE_ID)))
                .thenReturn(1);
        SysHashChain block = new SysHashChain();
        block.setBlockSeq(730L);
        block.setDataHash("rectify-close-hash");
        when(hashChain.append(eq("RECTIFY_CLOSE"), eq(ISSUE_ID), eq(ISSUE_NO), anyMap(), eq(2L)))
                .thenReturn(block);

        Result<Map<String, Object>> result =
                controller.close(ISSUE_NO, Map.of("comment", "材料齐全"));

        assertEquals(0, result.getCode());
        assertEquals("CLOSED", result.getData().get("status"));
        assertEquals(730L, result.getData().get("blockSeq"));
        verify(events).publishEvent(any(BizNotificationEvent.class));
    }

    @Test
    void closeRejectsIssueNotInRectifyingState() {
        DataScopeContext.set(DataScopeContext.Scope.ALL, 1L, 2L, "gov", null);
        when(jdbc.queryForList(contains("FROM ent_rectify_issue i"), eq(ISSUE_NO)))
                .thenReturn(List.of(issue("待整改")));

        Result<Map<String, Object>> result = controller.close(ISSUE_NO, Map.of());

        assertEquals(409, result.getCode());
        verify(jdbc, never()).update(contains("SET status='CLOSED'"), any(), any(), any());
    }

    @Test
    void selfScopeCannotClose() {
        DataScopeContext.set(DataScopeContext.Scope.SELF, 11L, 77L, "gov", null);

        Result<Map<String, Object>> result = controller.close(ISSUE_NO, Map.of());

        assertEquals(403, result.getCode());
        verify(jdbc, never()).queryForList(contains("FROM ent_rectify_issue i"));
    }
}
