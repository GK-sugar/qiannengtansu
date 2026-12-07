package com.qnct.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.qnct.common.BizException;
import com.qnct.entity.EntEvidenceChain;
import com.qnct.mapper.EntEvidenceChainMapper;
import org.junit.jupiter.api.BeforeEach;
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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 证据链服务：机构隔离、越权删除拦截、SQL 含 org/type 过滤。
 */
@ExtendWith(MockitoExtension.class)
class EvidenceChainServiceTest {

    @Mock
    private EntEvidenceChainMapper mapper;
    @Mock
    private JdbcTemplate jdbc;

    private EvidenceChainService service;

    @BeforeEach
    void setUp() {
        service = new EvidenceChainService(mapper, jdbc);
    }

    @Test
    void listByBizIsScopedToOrg() {
        when(mapper.selectList(any())).thenReturn(List.of());
        service.listByBiz("REPORT", 5320L, 1001L);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<QueryWrapper<EntEvidenceChain>> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(mapper).selectList(captor.capture());
        assertTrue(captor.getValue().getSqlSegment().contains("org_id"));
        assertTrue(captor.getValue().getParamNameValuePairs().containsValue(1001L));
    }

    @Test
    void deleteRejectsOtherOrg() {
        EntEvidenceChain row = new EntEvidenceChain();
        row.setId(9L);
        row.setOrgId(1002L);
        when(mapper.selectById(9L)).thenReturn(row);

        assertThrows(BizException.class, () -> service.delete(9L, 1001L));
        verify(mapper, never()).deleteById(anyLong());
    }

    @Test
    void deleteMissingReturns404() {
        when(mapper.selectById(999L)).thenReturn(null);
        when(jdbc.queryForObject(contains("COUNT(*) FROM ent_evidence_chain"), eq(Long.class), eq(999L)))
                .thenReturn(0L);

        BizException error = assertThrows(BizException.class, () -> service.delete(999L, 1001L));

        assertEquals(404, error.getCode());
        verify(mapper, never()).deleteById(anyLong());
    }

    @Test
    void deleteAlreadyDeletedIsIdempotent() {
        when(mapper.selectById(999L)).thenReturn(null);
        when(jdbc.queryForObject(contains("COUNT(*) FROM ent_evidence_chain"), eq(Long.class), eq(999L)))
                .thenReturn(1L);

        Map<String, Object> result = service.delete(999L, 1001L);

        assertEquals(true, result.get("deleted"));
        assertEquals(true, result.get("already"));
        verify(mapper, never()).deleteById(anyLong());
    }

    @Test
    void deleteActiveRowSucceeds() {
        EntEvidenceChain row = new EntEvidenceChain();
        row.setId(9L);
        row.setOrgId(1001L);
        when(mapper.selectById(9L)).thenReturn(row);
        when(mapper.deleteById(9L)).thenReturn(1);

        Map<String, Object> result = service.delete(9L, 1001L);

        assertEquals(true, result.get("deleted"));
        assertFalse((Boolean) result.get("already"));
        verify(mapper).deleteById(9L);
    }

    @Test
    void previewSqlFiltersOrgAndBizType() {
        when(jdbc.queryForList(anyString(), eq(5320L), eq(1001L), eq("REPORT")))
                .thenReturn(List.of(Map.of("id", 1)));
        service.listAllForReport(5320L, 1001L, "REPORT");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(sql.capture(), eq(5320L), eq(1001L), eq("REPORT"));
        assertTrue(sql.getValue().contains("e.org_id"));
        assertTrue(sql.getValue().contains("e.biz_type"));
        assertTrue(sql.getValue().contains("f.file_name"));
    }
}
