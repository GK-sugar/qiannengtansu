package com.qnct.controller.national;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.qnct.common.Result;
import com.qnct.entity.NatBlacklist;
import com.qnct.mapper.NatBlacklistMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 黑名单冻结/解除：不存在 id 404，空 entName 400，重复操作幂等。
 */
@ExtendWith(MockitoExtension.class)
class NationalBlacklistControllerTest {

    @Mock
    private NatBlacklistMapper blacklistMapper;

    private NationalBlacklistController controller;

    @BeforeEach
    void setUp() {
        controller = new NationalBlacklistController(blacklistMapper);
    }

    @Test
    void freezeMissingIdReturns404() {
        when(blacklistMapper.selectById(999999L)).thenReturn(null);

        Result<Map<String, Object>> result = controller.freeze(Map.of("id", "999999"));

        assertEquals(404, result.getCode());
        verify(blacklistMapper, never()).updateById(any(NatBlacklist.class));
        verify(blacklistMapper, never()).update(isNull(), any(Wrapper.class));
    }

    @Test
    void freezeWithoutIdOrEntNameReturns400() {
        Result<Map<String, Object>> result = controller.freeze(Map.of("id", "abc", "entName", "  "));

        assertEquals(400, result.getCode());
        verify(blacklistMapper, never()).selectById(any());
    }

    @Test
    void freezeAlreadyFrozenIsIdempotent() {
        when(blacklistMapper.selectById(7L)).thenReturn(row(7L, "贵州某矿业", "FROZEN"));

        Result<Map<String, Object>> result = controller.freeze(Map.of("id", "7"));

        assertEquals(0, result.getCode());
        assertEquals(true, result.getData().get("frozen"));
        assertEquals(true, result.getData().get("already"));
        verify(blacklistMapper, never()).updateById(any(NatBlacklist.class));
    }

    @Test
    void freezeActiveRecordUpdatesStatus() {
        when(blacklistMapper.selectById(7L)).thenReturn(row(7L, "贵州某矿业", "NOTIFIED"));
        when(blacklistMapper.updateById(any(NatBlacklist.class))).thenReturn(1);

        Result<Map<String, Object>> result = controller.freeze(Map.of("id", "7"));

        assertEquals(0, result.getCode());
        assertEquals(false, result.getData().get("already"));
        assertEquals("贵州某矿业", result.getData().get("entName"));
        verify(blacklistMapper).updateById(any(NatBlacklist.class));
    }

    @Test
    void freezeUpdateAffectingNoRowsReturns404() {
        when(blacklistMapper.selectById(7L)).thenReturn(row(7L, "贵州某矿业", "NOTIFIED"));
        when(blacklistMapper.updateById(any(NatBlacklist.class))).thenReturn(0);

        Result<Map<String, Object>> result = controller.freeze(Map.of("id", "7"));

        assertEquals(404, result.getCode());
    }

    @Test
    void releaseMissingIdReturns404() {
        when(blacklistMapper.selectById(999999L)).thenReturn(null);

        Result<Map<String, Object>> result = controller.release(Map.of("id", "999999"));

        assertEquals(404, result.getCode());
        verify(blacklistMapper, never()).updateById(any(NatBlacklist.class));
    }

    @Test
    void releaseAlreadyObservingIsIdempotent() {
        when(blacklistMapper.selectById(7L)).thenReturn(row(7L, "贵州某矿业", "OBSERVING"));

        Result<Map<String, Object>> result = controller.release(Map.of("id", "7"));

        assertEquals(0, result.getCode());
        assertEquals(true, result.getData().get("released"));
        assertEquals(true, result.getData().get("already"));
        verify(blacklistMapper, never()).updateById(any(NatBlacklist.class));
    }

    @Test
    void freezeByEntNameWithoutRecordReturns404() {
        when(blacklistMapper.selectList(any(Wrapper.class))).thenReturn(List.of());

        Result<Map<String, Object>> result = controller.freeze(Map.of("entName", "不存在的企业"));

        assertEquals(404, result.getCode());
        verify(blacklistMapper, never()).update(isNull(), any(Wrapper.class));
    }

    @Test
    void freezeByEntNameUpdatesAndIsIdempotentWhenAlreadyFrozen() {
        when(blacklistMapper.selectList(any(Wrapper.class)))
                .thenReturn(List.of(row(7L, "贵州某矿业", "NOTIFIED")));
        when(blacklistMapper.update(isNull(), any(Wrapper.class))).thenReturn(1);

        Result<Map<String, Object>> result = controller.freeze(Map.of("entName", "贵州某矿业"));

        assertEquals(0, result.getCode());
        assertEquals(false, result.getData().get("already"));
        verify(blacklistMapper).update(isNull(), any(Wrapper.class));
    }

    private NatBlacklist row(Long id, String entName, String status) {
        NatBlacklist row = new NatBlacklist();
        row.setId(id);
        row.setEntName(entName);
        row.setPenaltyStatus(status);
        return row;
    }
}
