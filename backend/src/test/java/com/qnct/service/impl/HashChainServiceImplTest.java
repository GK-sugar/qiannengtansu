package com.qnct.service.impl;

import com.qnct.common.Constants;
import com.qnct.entity.SysHashChain;
import com.qnct.mapper.SysHashChainMapper;
import com.qnct.service.HashChainService;
import com.qnct.util.Sha256Util;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HashChainServiceImplTest {

    private final SysHashChainMapper mapper = mock(SysHashChainMapper.class);
    private final com.qnct.alert.AlertService alertService = mock(com.qnct.alert.AlertService.class);
    private final HashChainServiceImpl service = new HashChainServiceImpl(mapper, new ObjectMapper(), null, alertService);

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
        when(mapper.selectOne(any())).thenThrow(new IllegalStateException("database unavailable"));

        assertThrows(IllegalStateException.class, () -> service.append("PASSPORT", 1L, "P1", java.util.Map.of("a", 1), 1L));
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
