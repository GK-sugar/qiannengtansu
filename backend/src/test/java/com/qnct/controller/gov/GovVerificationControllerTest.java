package com.qnct.controller.gov;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.service.FileService;
import com.qnct.service.HashChainService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * EPD 核查回归测试：
 *   - 列表 SQL 必须使用 sys_org.name，不能再出现 org_name / ||；
 *   - 审批/驳回必须写 EPD_ISSUANCE 发现项；
 *   - 查询异常必须冒泡，不能静默返回空列表。
 */
@ExtendWith(MockitoExtension.class)
class GovVerificationControllerTest {

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private FileService files;
    @Mock
    private HashChainService hashChain;

    private GovVerificationController controller() {
        return new GovVerificationController(jdbc, files, hashChain);
    }

    @Test
    void epdListUsesSysOrgNameAndReturnsRows() {
        when(jdbc.queryForList(contains("FROM ent_product_footprint f")))
                .thenReturn(List.of(Map.of("id", 1, "epd_status", "DECLARED")));

        Result<List<Map<String, Object>>> result = controller().epdList(null, null, null);

        assertEquals(0, result.getCode());
        assertEquals(1, result.getData().size());
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(sql.capture());
        assertTrue(sql.getValue().contains("o.name AS org_name"));
        assertFalse(sql.getValue().contains("o.org_name"));
        assertFalse(sql.getValue().contains("||"));
    }

    @Test
    void epdApproveWritesClosedFinding() {
        when(jdbc.queryForList(contains("SELECT f.epd_status"), eq(1L)))
                .thenReturn(List.of(Map.of("epd_status", "DECLARED")));
        when(jdbc.update(contains("UPDATE ent_product_footprint SET epd_status='VERIFIED'"), eq(1L)))
                .thenReturn(1);
        when(jdbc.update(contains("INSERT INTO gov_verification_finding"), any(), eq(1L)))
                .thenReturn(1);

        Result<Map<String, Object>> result = controller().epdApprove(Map.of("id", 1));

        assertEquals(0, result.getCode());
        assertEquals("VERIFIED", result.getData().get("status"));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(sql.capture(), any(), eq(1L));
        String findingSql = sql.getValue();
        assertTrue(findingSql.contains("CONCAT"));
        assertTrue(findingSql.contains("o.name"));
        assertTrue(findingSql.contains("EPD_APPROVED"));
        assertTrue(findingSql.contains("'CLOSED'"));
    }

    @Test
    void epdRejectWritesOpenFinding() {
        when(jdbc.queryForList(contains("SELECT f.epd_status"), eq(1L)))
                .thenReturn(List.of(Map.of("epd_status", "DECLARED")));
        when(jdbc.update(contains("UPDATE ent_product_footprint SET epd_status='REJECTED'"), eq(1L)))
                .thenReturn(1);
        when(jdbc.update(contains("INSERT INTO gov_verification_finding"), any(), eq(1L)))
                .thenReturn(1);

        Result<Map<String, Object>> result = controller().epdReject(Map.of("id", 1));

        assertEquals(0, result.getCode());
        assertEquals("REJECTED", result.getData().get("status"));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(sql.capture(), any(), eq(1L));
        String findingSql = sql.getValue();
        assertTrue(findingSql.contains("CONCAT"));
        assertTrue(findingSql.contains("EPD_REJECTED"));
        assertTrue(findingSql.contains("'OPEN'"));
    }

    @Test
    void epdListFailureThrowsInsteadOfReturningEmpty() {
        when(jdbc.queryForList(contains("FROM ent_product_footprint f")))
                .thenThrow(new RuntimeException("boom"));

        BizException e = assertThrows(BizException.class, () -> controller().epdList(null, null, null));

        assertEquals(500, e.getCode());
        assertTrue(e.getMessage().contains("EPD 核查列表加载失败"));
    }

    @Test
    void addFindingWritesNullForBlankOwnerAndDeadline() {
        Result<Map<String, Object>> result = controller().addFinding(Map.of(
                "content", "发现项内容", "owner", "  ", "deadline", ""));

        assertEquals(0, result.getCode());
        verify(jdbc).update(contains("INSERT INTO gov_verification_finding"),
                isNull(), isNull(), isNull(), isNull(),
                eq("FINDING"), eq("发现项内容"), eq("中"), isNull(), isNull());
    }

    @Test
    void addFindingKeepsProvidedOwnerAndDeadline() {
        Result<Map<String, Object>> result = controller().addFinding(Map.of(
                "content", "发现项内容", "owner", "张三", "deadline", "2026-12-31"));

        assertEquals(0, result.getCode());
        verify(jdbc).update(contains("INSERT INTO gov_verification_finding"),
                isNull(), isNull(), isNull(), isNull(),
                eq("FINDING"), eq("发现项内容"), eq("中"), eq("张三"), eq("2026-12-31"));
    }

    @Test
    void findingsFailureThrowsInsteadOfReturningEmpty() {
        when(jdbc.queryForList(contains("FROM gov_verification_finding"), eq("OPEN")))
                .thenThrow(new RuntimeException("boom"));

        BizException e = assertThrows(BizException.class, () -> controller().findings(null, "OPEN", null, null));

        assertEquals(500, e.getCode());
        assertTrue(e.getMessage().contains("核查发现项加载失败"));
    }
}
