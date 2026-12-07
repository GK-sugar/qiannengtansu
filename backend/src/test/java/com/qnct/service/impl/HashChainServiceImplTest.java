package com.qnct.service.impl;

import com.qnct.common.BizException;
import com.qnct.common.Constants;
import com.qnct.entity.SysHashChain;
import com.qnct.mapper.SysHashChainMapper;
import com.qnct.service.HashChainService;
import com.qnct.util.Sha256Util;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HashChainServiceImplTest {

    private final SysHashChainMapper mapper = mock(SysHashChainMapper.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final com.qnct.alert.AlertService alertService = mock(com.qnct.alert.AlertService.class);
    private final HashChainServiceImpl service = new HashChainServiceImpl(
            mapper, new ObjectMapper(), jdbc, null, alertService);

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "salt", "salt");
    }

    @Test
    void verifiesContinuousChain() {
        SysHashChain first = block(401L, Constants.GENESIS_PREV_HASH, "p1");
        SysHashChain second = block(402L, first.getDataHash(), "p2");
        when(mapper.selectList(any())).thenReturn(List.of(first, second));

        assertTrue(service.verifyAll().stream().allMatch(HashChainService.HashVerifyResult::ok));
    }

    @Test
    void detectsTamperedPayload() {
        SysHashChain first = block(401L, Constants.GENESIS_PREV_HASH, "p1");
        SysHashChain second = block(402L, first.getDataHash(), "p2");
        second.setPayloadJson("tampered");
        when(mapper.selectList(any())).thenReturn(List.of(first, second));

        assertFalse(service.verifyAll().stream().allMatch(HashChainService.HashVerifyResult::ok));
    }

    @Test
    void appendDoesNotFallBackToMemoryOnDatabaseFailure() {
        when(jdbc.queryForObject(anyString(), eq(Long.class))).thenReturn(1L);
        when(mapper.selectOne(any())).thenThrow(new IllegalStateException("database unavailable"));

        assertThrows(IllegalStateException.class, () -> service.append("PASSPORT", 1L, "P1", java.util.Map.of("a", 1), 1L));
    }

    @Test
    void appendAllocatesSequenceUnderDatabaseLock() {
        when(jdbc.queryForObject(contains("sys_chain_sequence"), eq(Long.class))).thenReturn(484L);
        SysHashChain prev = block(483L, Constants.GENESIS_PREV_HASH, "p483");
        when(mapper.selectOne(any())).thenReturn(prev);

        SysHashChain block = service.append("REPORT", 1001L, "R1", java.util.Map.of("a", 1), 4L);

        assertEquals(484L, block.getBlockSeq());
        assertEquals(prev.getDataHash(), block.getPrevHash());
        verify(jdbc).update(contains("next_seq = next_seq + 1"));
        verify(mapper).insert(block);
    }

    /**
     * ISSUE-21 回归：序列行锁等待超时/死锁时做短退避重试，而不是直接 500。
     */
    @Test
    void appendRetriesWhenSequenceRowIsLocked() {
        when(jdbc.queryForObject(contains("sys_chain_sequence"), eq(Long.class)))
                .thenThrow(new CannotAcquireLockException("Lock wait timeout exceeded"))
                .thenReturn(484L);
        SysHashChain prev = block(483L, Constants.GENESIS_PREV_HASH, "p483");
        when(mapper.selectOne(any())).thenReturn(prev);

        SysHashChain block = service.append("REPORT", 1001L, "R1", java.util.Map.of("a", 1), 4L);

        assertEquals(484L, block.getBlockSeq());
        verify(jdbc, times(2)).queryForObject(contains("sys_chain_sequence"), eq(Long.class));
    }

    @Test
    void appendReturns409WhenLockRetriesExhausted() {
        when(jdbc.queryForObject(contains("sys_chain_sequence"), eq(Long.class)))
                .thenThrow(new CannotAcquireLockException("Lock wait timeout exceeded"));

        BizException error = assertThrows(BizException.class, () ->
                service.append("REPORT", 1001L, "R1", java.util.Map.of("a", 1), 4L));

        assertEquals(409, error.getCode());
        verify(mapper, never()).insert(any(SysHashChain.class));
    }

    private SysHashChain block(long seq, String prevHash, String payload) {
        SysHashChain block = new SysHashChain();
        block.setBlockSeq(seq);
        block.setPrevHash(prevHash);
        block.setPayloadJson(payload);
        block.setDataHash(Sha256Util.hex("salt" + prevHash + Sha256Util.hex(payload + "salt")));
        block.setBizType("PASSPORT");
        block.setBizId(1L);
        block.setBizNo("P" + seq);
        return block;
    }
}
