package com.qnct.controller.gov;

import com.qnct.common.Result;
import com.qnct.security.DataScopeContext;
import com.qnct.service.FileService;
import com.qnct.service.HashChainService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ISSUE-19 回归：EPD 发现项（task_id 为 NULL）必须纳入市州数据范围与汇总统计，
 * 且审批/驳回状态守卫保证重复提交不重复落库。
 */
@ExtendWith(MockitoExtension.class)
class GovVerificationScopeTest {

    private static final long EPD_ID = 88L;

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private FileService files;
    @Mock
    private HashChainService hashChain;

    private GovVerificationController controller;

    @BeforeEach
    void setUp() {
        DataScopeContext.set(DataScopeContext.Scope.REGION, 900L, 1L, "gov", "贵阳市");
        controller = new GovVerificationController(jdbc, files, hashChain);
    }

    @AfterEach
    void tearDown() {
        DataScopeContext.clear();
    }

    @Test
    void regionFindingsScopeCoversFindingsWithoutTask() {
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());

        controller.findings(null, null, null, null);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(sql.capture(), eq("贵阳市"));
        assertTrue(sql.getValue().contains("org_id IN (SELECT id FROM sys_org WHERE deleted=0 AND city=?)"),
                "REGION 范围必须按 org_id 过滤，才能覆盖 task_id 为 NULL 的 EPD 发现项");
        assertFalse(sql.getValue().contains("task_id IN (SELECT"), "不能再只按 task_id 过滤");
    }

    @Test
    void summaryCountsEpdFindingsWithSameScope() {
        Map<String, Object> counts = new LinkedHashMap<>();
        counts.put("finding_total", 4);
        counts.put("open_count", 2);
        counts.put("closed_count", 2);
        when(jdbc.queryForMap(anyString(), any(Object[].class))).thenReturn(counts);

        Result<Map<String, Object>> result = controller.summary();

        assertEquals(0, result.getCode());
        assertEquals(4, result.getData().get("finding_total"));
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc, times(2)).queryForMap(sql.capture(), eq("贵阳市"));
        assertTrue(sql.getAllValues().stream().anyMatch(s -> s.contains("gov_verification_finding")
                        && s.contains("org_id IN (SELECT id FROM sys_org WHERE deleted=0 AND city=?)")),
                "summary 的发现项统计必须与 findings 使用同一 org_id 范围");
    }

    @Test
    void regionFindingsPaginationReturnsTotalAndUsesLimitOffset() {
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of(Map.of("id", 1)));
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(42L);

        Result<List<Map<String, Object>>> page = controller.findings(null, null, 2, 20);

        assertEquals(0, page.getCode());
        assertEquals(42L, page.getTotal());
        assertEquals(1, page.getData().size());

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(sql.capture(), eq("贵阳市"), eq(20), eq(20));
        assertTrue(sql.getValue().contains("LIMIT ? OFFSET ?"));
    }

    @Test
    void approveRejectsNonDeclaredStatusWith409() {
        when(jdbc.queryForList(contains("SELECT f.epd_status"), eq(EPD_ID)))
                .thenReturn(List.of(Map.of("epd_status", "DRAFT", "city", "贵阳市")));

        Result<Map<String, Object>> result = controller.epdApprove(Map.of("id", EPD_ID));

        assertEquals(409, result.getCode());
    }

    @Test
    void repeatedApproveDoesNotInsertDuplicateFinding() {
        when(jdbc.queryForList(contains("SELECT f.epd_status"), eq(EPD_ID)))
                .thenReturn(List.of(Map.of("epd_status", "DECLARED", "city", "贵阳市")),
                        List.of(Map.of("epd_status", "VERIFIED", "city", "贵阳市")));
        when(jdbc.update(contains("UPDATE ent_product_footprint SET epd_status='VERIFIED'"), eq(EPD_ID)))
                .thenReturn(1);

        Result<Map<String, Object>> first = controller.epdApprove(Map.of("id", EPD_ID));
        Result<Map<String, Object>> second = controller.epdApprove(Map.of("id", EPD_ID));

        assertEquals(0, first.getCode());
        assertEquals(0, second.getCode());
        assertEquals(true, second.getData().get("already"));
        verify(jdbc, times(1)).update(contains("INSERT INTO gov_verification_finding"), anyString(), eq(EPD_ID));
    }

    @Test
    void selfScopeSummaryUsesOwnTaskScope() {
        DataScopeContext.set(DataScopeContext.Scope.SELF, 11L, 77L, "gov", null);
        Map<String, Object> counts = new LinkedHashMap<>();
        when(jdbc.queryForMap(anyString(), any(Object[].class))).thenReturn(counts);

        controller.summary();

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc, times(2)).queryForMap(sql.capture(), eq(77L), eq(77L));
        assertTrue(sql.getAllValues().stream().anyMatch(s -> s.contains("gov_inspection_task")
                        && s.contains("(t.executor_id=? OR t.leader_id=?)")),
                "summary 任务统计必须限定本人执行/负责的任务");
        assertTrue(sql.getAllValues().stream().anyMatch(s -> s.contains("gov_verification_finding")
                        && s.contains("f.task_id IN (SELECT id FROM gov_inspection_task")),
                "summary 发现项统计必须限定本人任务");
    }

    @Test
    void selfScopeTasksFilterByExecutorOrLeader() {
        DataScopeContext.set(DataScopeContext.Scope.SELF, 11L, 77L, "gov", null);
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());

        controller.tasks(null, null);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(sql.capture(), eq(77L), eq(77L));
        assertTrue(sql.getValue().contains("(t.executor_id=? OR t.leader_id=?)"),
                "SELF 账号的核查任务必须按执行人/负责人过滤");
    }

    @Test
    void selfScopeFindingsOnlyUnderOwnTasks() {
        DataScopeContext.set(DataScopeContext.Scope.SELF, 11L, 77L, "gov", null);
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());

        controller.findings(null, null, null, null);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(sql.capture(), eq(77L), eq(77L));
        assertTrue(sql.getValue().contains("task_id IN (SELECT id FROM gov_inspection_task"),
                "SELF 账号的发现项必须限定在本人负责的核查任务内");
    }

    @Test
    void selfScopeEpdListEmptyAndWritesForbidden() {
        DataScopeContext.set(DataScopeContext.Scope.SELF, 11L, 77L, "gov", null);

        Result<List<Map<String, Object>>> list = controller.epdList(null, null, null);
        assertEquals(0, list.getCode());
        assertTrue(list.getData().isEmpty());

        assertEquals(403, controller.epdApprove(Map.of("id", EPD_ID)).getCode());
        assertEquals(403, controller.epdReject(Map.of("id", EPD_ID)).getCode());
        assertEquals(403, controller.epdIssue(EPD_ID).getCode());
    }
}
