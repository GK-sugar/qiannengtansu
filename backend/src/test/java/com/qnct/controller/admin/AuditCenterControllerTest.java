package com.qnct.controller.admin;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.common.BizException;
import com.qnct.common.PageResult;
import com.qnct.common.Result;
import com.qnct.entity.SysAuditLog;
import com.qnct.entity.SysAuditSnapshot;
import com.qnct.mapper.SysAuditLogMapper;
import com.qnct.mapper.SysAuditSnapshotMapper;
import com.qnct.service.HashChainService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditCenterControllerTest {

    @Mock
    private SysAuditLogMapper auditMapper;
    @Mock
    private SysAuditSnapshotMapper snapshotMapper;
    @Mock
    private HashChainService hashChain;
    @Mock
    private JdbcTemplate jdbc;

    private AuditCenterController controller;

    @BeforeEach
    void setUp() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, SysAuditLog.class);
        TableInfoHelper.initTableInfo(assistant, SysAuditSnapshot.class);
        controller = new AuditCenterController(auditMapper, snapshotMapper, hashChain, new ObjectMapper(), jdbc);
    }

    @Test
    void changeWithoutSnapshotDoesNotParseResultAsJson() {
        when(auditMapper.selectById(7300L)).thenReturn(log(7300L, "FAIL"));
        when(snapshotMapper.selectOne(any())).thenReturn(null);

        Result<Map<String, Object>> result = controller.change(7300L);

        assertEquals(0, result.getCode());
        assertEquals(false, result.getData().get("snapshotAvailable"));
        assertEquals("FAIL", result.getData().get("result"));
        assertNull(result.getData().get("before"));
        assertTrue(String.valueOf(result.getData().get("message")).contains("未采集"));
    }

    @Test
    void changeWithSnapshotReturnsBeforeAfterAndChangedFields() {
        when(auditMapper.selectById(7300L)).thenReturn(log(7300L, "SUCCESS"));
        SysAuditSnapshot snapshot = snapshot();
        when(snapshotMapper.selectOne(any())).thenReturn(snapshot);

        Result<Map<String, Object>> result = controller.change(7300L);

        assertEquals(true, result.getData().get("snapshotAvailable"));
        assertNotNull(result.getData().get("before"));
        assertNotNull(result.getData().get("after"));
        assertEquals(List.of("status"), result.getData().get("changedFields"));
    }

    @Test
    void malformedSnapshotJsonDegradesInsteadOfThrowing() {
        when(auditMapper.selectById(7300L)).thenReturn(log(7300L, "SUCCESS"));
        SysAuditSnapshot snapshot = snapshot();
        snapshot.setBeforeJson("not-json");
        snapshot.setAfterJson("{broken");
        when(snapshotMapper.selectOne(any())).thenReturn(snapshot);

        Result<Map<String, Object>> result = controller.change(7300L);

        assertEquals(false, result.getData().get("snapshotAvailable"));
    }

    @Test
    void changeReturnsHashChainSeqFromSnapshotJson() {
        when(auditMapper.selectById(7300L)).thenReturn(log(7300L, "SUCCESS"));
        SysAuditSnapshot snapshot = snapshot();
        snapshot.setAfterJson("{\"status\":\"APPROVED\",\"hash_chain_seq\":42}");
        when(snapshotMapper.selectOne(any())).thenReturn(snapshot);

        Result<Map<String, Object>> result = controller.change(7300L);

        assertEquals(42L, ((Number) result.getData().get("hashChainSeq")).longValue());
    }

    @Test
    void changeFallsBackToLatestChainBlockByBusinessNo() {
        when(auditMapper.selectById(7300L)).thenReturn(log(7300L, "SUCCESS"));
        when(snapshotMapper.selectOne(any())).thenReturn(snapshot());
        when(jdbc.queryForList(contains("FROM sys_hash_chain WHERE biz_no"), eq(Long.class), eq("1")))
                .thenReturn(List.of(88L));

        Result<Map<String, Object>> result = controller.change(7300L);

        assertEquals(88L, ((Number) result.getData().get("hashChainSeq")).longValue());
    }

    @Test
    void logListCarriesHasSnapshotFlag() {
        SysAuditLog row = log(1L, "SUCCESS");
        Page<SysAuditLog> page = new Page<>(1, 10);
        page.setTotal(1);
        page.setRecords(List.of(row));
        when(auditMapper.selectPage(any(), any())).thenReturn(page);
        when(snapshotMapper.selectList(any())).thenReturn(List.of());

        Result<PageResult<AuditCenterController.AuditLogView>> result = controller.logs(1, 10, null, null);

        assertEquals(0, result.getCode());
        assertEquals(1, result.getData().getRecords().size());
        assertFalse(result.getData().getRecords().get(0).hasSnapshot());
    }

    @Test
    void logListRejectsInvalidPageAndSize() {
        assertEquals(400, assertThrows(BizException.class, () -> controller.logs(0, 10, null, null)).getCode());
        assertEquals(400, assertThrows(BizException.class, () -> controller.logs(1, 0, null, null)).getCode());
        assertEquals(400, assertThrows(BizException.class, () -> controller.logs(1, -1, null, null)).getCode());
    }

    @Test
    void logListRejectsOversizedPageSize() {
        BizException error = assertThrows(BizException.class,
                () -> controller.logs(1, 100_000, null, null));
        assertEquals(400, error.getCode());
        assertTrue(error.getMessage().contains("100"));
    }

    private SysAuditLog log(Long id, String result) {
        SysAuditLog log = new SysAuditLog();
        log.setId(id);
        log.setModule("AUTH");
        log.setAction("LOGIN");
        log.setUsername("u10");
        log.setRealName("宋经理");
        log.setResult(result);
        log.setResponseStatus(500);
        log.setRequestParams("{\"page\":1}");
        return log;
    }

    private SysAuditSnapshot snapshot() {
        SysAuditSnapshot snapshot = new SysAuditSnapshot();
        snapshot.setAuditLogId(7300L);
        snapshot.setResourceType("TEST_RESOURCE");
        snapshot.setResourceKey("1");
        snapshot.setOperation("UPDATE");
        snapshot.setBeforeJson("{\"status\":\"PENDING\"}");
        snapshot.setAfterJson("{\"status\":\"DONE\"}");
        snapshot.setChangedFields("status");
        return snapshot;
    }
}
