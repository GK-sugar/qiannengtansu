package com.qnct.controller.admin;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.entity.SysHashChain;
import com.qnct.event.BizNotificationEvent;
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

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** ISSUE-40：授信审批通过必须回写信誉档案额度并上链。 */
@ExtendWith(MockitoExtension.class)
class AdminFinanceControllerTest {

    private static final long APPLY_ID = 6301L;
    private static final long ORG_ID = 1001L;
    private static final long ADMIN_ID = 1L;

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private HashChainService hashChain;
    @Mock
    private ApplicationEventPublisher events;

    private AdminFinanceController controller;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(ADMIN_ID, "superadmin", "平台管理员", "admin",
                0L, "黔能碳溯平台", "ROLE_SUPER_ADMIN", "ALL");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        controller = new AdminFinanceController(jdbc, hashChain, events);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private Map<String, Object> apply(String status) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", APPLY_ID);
        row.put("apply_no", "FI-2026-0001");
        row.put("org_id", ORG_ID);
        row.put("status", status);
        row.put("apply_quota", new BigDecimal("1200"));
        return row;
    }

    @Test
    void approveWritesBackCreditQuotaAndChain() {
        when(jdbc.queryForList(contains("FROM fin_credit_apply a"), eq(APPLY_ID)))
                .thenReturn(List.of(apply("SUBMITTED")));
        when(jdbc.update(contains("SET status='APPROVED'"), eq(new BigDecimal("1500")),
                eq(ADMIN_ID), eq("通过"), eq(APPLY_ID))).thenReturn(1);
        when(jdbc.update(contains("UPDATE fin_credit_profile SET credit_quota"), eq(new BigDecimal("1500")),
                eq(ORG_ID))).thenReturn(1);
        SysHashChain block = new SysHashChain();
        block.setBlockSeq(720L);
        block.setDataHash("finance-hash");
        when(hashChain.append(eq("FINANCE_APPROVE"), eq(APPLY_ID), eq("FI-2026-0001"),
                anyMap(), eq(ADMIN_ID))).thenReturn(block);

        Result<Map<String, Object>> result =
                controller.approve(APPLY_ID, Map.of("approvedQuota", 1500, "comment", "通过"));

        assertEquals(0, result.getCode());
        assertEquals(720L, result.getData().get("blockSeq"));
        verify(jdbc).update(contains("UPDATE fin_credit_profile SET credit_quota"),
                eq(new BigDecimal("1500")), eq(ORG_ID));
        verify(events).publishEvent(any(BizNotificationEvent.class));
    }

    @Test
    void approveFailsWhenCreditProfileMissing() {
        when(jdbc.queryForList(contains("FROM fin_credit_apply a"), eq(APPLY_ID)))
                .thenReturn(List.of(apply("SUBMITTED")));
        when(jdbc.update(contains("SET status='APPROVED'"), eq(new BigDecimal("1200")),
                eq(ADMIN_ID), eq("通过"), eq(APPLY_ID))).thenReturn(1);
        when(jdbc.update(contains("UPDATE fin_credit_profile SET credit_quota"),
                eq(new BigDecimal("1200")), eq(ORG_ID))).thenReturn(0);

        BizException error = assertThrows(BizException.class,
                () -> controller.approve(APPLY_ID, Map.of("comment", "通过")));

        assertEquals(409, error.getCode());
        verify(hashChain, never()).append(anyString(), eq(APPLY_ID), anyString(), anyMap(), eq(ADMIN_ID));
    }

    @Test
    void rejectRecordsReasonWithoutQuotaWriteback() {
        when(jdbc.queryForList(contains("FROM fin_credit_apply a"), eq(APPLY_ID)))
                .thenReturn(List.of(apply("APPROVING")));
        when(jdbc.update(contains("SET status='REJECTED'"), eq(ADMIN_ID), eq("材料不足"), eq(APPLY_ID)))
                .thenReturn(1);

        Result<Map<String, Object>> result =
                controller.reject(APPLY_ID, Map.of("comment", "材料不足"));

        assertEquals(0, result.getCode());
        assertEquals("REJECTED", result.getData().get("status"));
        verify(jdbc, never()).update(contains("UPDATE fin_credit_profile SET credit_quota"),
                any(Object[].class));
    }
}
