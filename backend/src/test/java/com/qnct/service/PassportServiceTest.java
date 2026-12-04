package com.qnct.service;

import com.qnct.common.BizException;
import com.qnct.entity.CarbonPassport;
import com.qnct.entity.SysHashChain;
import com.qnct.entity.SysOrg;
import com.qnct.mapper.CarbonPassportMapper;
import com.qnct.mapper.SysOrgMapper;
import com.qnct.util.Sha256Util;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PassportServiceTest {

    private static final String SALT = "QNCT-SITE-SALT-2026";
    private final CarbonPassportMapper passportMapper = mock(CarbonPassportMapper.class);
    private final SysOrgMapper orgMapper = mock(SysOrgMapper.class);
    private final HashChainService hashChain = mock(HashChainService.class);
    private final PassportService service = new PassportService(passportMapper, orgMapper, hashChain, SALT);

    @Test
    void verifiesRealPassportAndChain() {
        CarbonPassport passport = passport("VALID", LocalDate.now().minusDays(1), LocalDate.now().plusDays(1));
        when(passportMapper.selectOne(any())).thenReturn(passport);
        when(orgMapper.selectById(1L)).thenReturn(org());
        when(hashChain.listByBiz("PASSPORT", 1L)).thenReturn(List.of(chainBlock()));
        when(hashChain.verifyAll()).thenReturn(List.of(new HashChainService.HashVerifyResult(
                401L, "PASSPORT", "P1", "hash", "hash", true)));

        Map<String, Object> result = service.verify("token");

        assertEquals("VERIFIED", result.get("status"));
        assertEquals("VERIFIED", result.get("chainStatus"));
        assertEquals("VALID", result.get("passportStatus"));
    }

    @Test
    void rejectsUnknownToken() {
        when(passportMapper.selectOne(any())).thenReturn(null);

        assertThrows(BizException.class, () -> service.verify("missing"));
    }

    @Test
    void reportsExpiredPassportEvenWhenChainIsValid() {
        CarbonPassport passport = passport("VALID", LocalDate.now().minusDays(10), LocalDate.now().minusDays(1));
        when(passportMapper.selectOne(any())).thenReturn(passport);
        when(orgMapper.selectById(1L)).thenReturn(org());
        when(hashChain.listByBiz("PASSPORT", 1L)).thenReturn(List.of(chainBlock()));
        when(hashChain.verifyAll()).thenReturn(List.of(new HashChainService.HashVerifyResult(
                401L, "PASSPORT", "P1", "hash", "hash", true)));

        Map<String, Object> result = service.verify("token");

        assertEquals("EXPIRED", result.get("passportStatus"));
        assertEquals("FAILED", result.get("status"));
    }

    @Test
    void reportsRevokedPassportAsFailed() {
        CarbonPassport passport = passport("REVOKED", LocalDate.now().minusDays(1), LocalDate.now().plusDays(1));
        when(passportMapper.selectOne(any())).thenReturn(passport);
        when(orgMapper.selectById(1L)).thenReturn(org());
        when(hashChain.listByBiz("PASSPORT", 1L)).thenReturn(List.of(chainBlock()));
        when(hashChain.verifyAll()).thenReturn(List.of(new HashChainService.HashVerifyResult(
                401L, "PASSPORT", "P1", "hash", "hash", true)));

        Map<String, Object> result = service.verify("token");

        assertEquals("REVOKED", result.get("passportStatus"));
        assertEquals("FAILED", result.get("status"));
    }

    @Test
    void reportsPassportHashMismatchAsFailed() {
        CarbonPassport passport = passport("VALID", LocalDate.now().minusDays(1), LocalDate.now().plusDays(1));
        passport.setHashValue("tampered");
        when(passportMapper.selectOne(any())).thenReturn(passport);
        when(orgMapper.selectById(1L)).thenReturn(org());
        when(hashChain.listByBiz("PASSPORT", 1L)).thenReturn(List.of(chainBlock()));
        when(hashChain.verifyAll()).thenReturn(List.of(new HashChainService.HashVerifyResult(
                401L, "PASSPORT", "P1", "hash", "hash", true)));

        Map<String, Object> result = service.verify("token");

        assertEquals("VALID", result.get("passportStatus"));
        assertEquals("DISCREPANCY", result.get("chainStatus"));
        assertEquals("FAILED", result.get("status"));
    }

    private CarbonPassport passport(String status, LocalDate from, LocalDate to) {
        CarbonPassport passport = new CarbonPassport();
        passport.setId(1L);
        passport.setOrgId(1L);
        passport.setPassportNo("P1");
        passport.setVerifyToken("token");
        passport.setHashValue(chainBlock().getDataHash());
        passport.setStatus(status);
        passport.setValidFrom(from);
        passport.setValidTo(to);
        return passport;
    }

    private SysOrg org() {
        SysOrg org = new SysOrg();
        org.setName("企业");
        return org;
    }

    private SysHashChain chainBlock() {
        SysHashChain block = new SysHashChain();
        block.setPrevHash("0".repeat(64));
        block.setPayloadJson("{\"passportNo\":\"P1\"}");
        block.setDataHash(Sha256Util.hex(SALT + block.getPrevHash()
                + Sha256Util.hex(block.getPayloadJson() + SALT)));
        block.setBlockSeq(401L);
        return block;
    }
}
