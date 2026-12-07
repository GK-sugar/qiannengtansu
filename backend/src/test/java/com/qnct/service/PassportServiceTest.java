package com.qnct.service;

import com.qnct.common.BizException;
import com.qnct.entity.CarbonPassport;
import com.qnct.entity.SysHashChain;
import com.qnct.entity.SysOrg;
import com.qnct.mapper.CarbonPassportMapper;
import com.qnct.mapper.SysOrgMapper;
import com.qnct.util.Sha256Util;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PassportServiceTest {

    private static final String SALT = "QNCT-SITE-SALT-2026";
    private final CarbonPassportMapper passportMapper = mock(CarbonPassportMapper.class);
    private final SysOrgMapper orgMapper = mock(SysOrgMapper.class);
    private final HashChainService hashChain = mock(HashChainService.class);
    private final FileService files = mock(FileService.class);
    private final PassportService service = new PassportService(passportMapper, orgMapper, hashChain,
            files, SALT, "https://qnct.example.gov.cn");

    @BeforeEach
    void stubFileStore() {
        when(files.store(anyString(), any(), anyString(), anyString(), any(byte[].class), any(), any()))
                .thenReturn(new FileService.Stored(11L, "passport_QR.png", "/tmp/qr.png", 128, "qr-sha"))
                .thenReturn(new FileService.Stored(12L, "passport.html", "/tmp/p.html", 256, "html-sha"));
    }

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

    @Test
    void issuePersistsPassportAndUsesRealIdAsChainBizId() {
        when(passportMapper.insert(any(CarbonPassport.class))).thenAnswer(invocation -> {
            CarbonPassport p = invocation.getArgument(0);
            p.setId(9001L);
            return 1;
        });
        SysHashChain block = new SysHashChain();
        block.setBlockSeq(501L);
        block.setDataHash("chain-hash");
        when(hashChain.append(eq("PASSPORT"), eq(9001L), anyString(), anyMap(), eq(7L)))
                .thenReturn(block);

        Map<String, Object> result = service.issue(1001L, 5641L, "精煤", "ISO 14067",
                new BigDecimal("3842.75"), new BigDecimal("0.1842"), "周司长", 7L);

        ArgumentCaptor<CarbonPassport> insertCaptor = ArgumentCaptor.forClass(CarbonPassport.class);
        verify(passportMapper).insert(insertCaptor.capture());
        CarbonPassport inserted = insertCaptor.getValue();
        assertEquals(5641L, inserted.getApplicationId());
        assertEquals(1001L, inserted.getOrgId());
        assertEquals(result.get("passportNo"), inserted.getPassportNo());
        assertNotNull(inserted.getVerifyToken());
        assertNotNull(inserted.getIssueTime());
        assertNotNull(inserted.getCreateTime());
        assertEquals("VALID", inserted.getStatus());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(hashChain).append(eq("PASSPORT"), eq(9001L), eq((String) result.get("passportNo")),
                payloadCaptor.capture(), eq(7L));
        assertEquals("VALID", payloadCaptor.getValue().get("status"));

        ArgumentCaptor<CarbonPassport> updateCaptor = ArgumentCaptor.forClass(CarbonPassport.class);
        verify(passportMapper).updateById(updateCaptor.capture());
        assertEquals("chain-hash", updateCaptor.getValue().getHashValue());
        assertEquals(11L, updateCaptor.getValue().getQrImgFileId());
        assertEquals(12L, updateCaptor.getValue().getPassportFileId());
        assertEquals("chain-hash", result.get("hashValue"));
        assertEquals(501L, result.get("hashChainSeq"));
        assertEquals(11L, result.get("qrFileId"));
        assertEquals(12L, result.get("passportFileId"));
        assertEquals("https://qnct.example.gov.cn/verify/" + inserted.getVerifyToken(),
                result.get("verifyUrl"));
    }

    @Test
    void issueFailsAndSkipsAnchorWhenChainWriteFails() {
        when(passportMapper.insert(any(CarbonPassport.class))).thenAnswer(invocation -> {
            CarbonPassport p = invocation.getArgument(0);
            p.setId(9002L);
            return 1;
        });
        when(hashChain.append(eq("PASSPORT"), eq(9002L), anyString(), anyMap(), eq(7L)))
                .thenThrow(new IllegalStateException("chain down"));

        assertThrows(BizException.class, () -> service.issue(1001L, 5641L, "精煤", "ISO 14067",
                new BigDecimal("3842.75"), new BigDecimal("0.1842"), "周司长", 7L));

        verify(passportMapper, never()).updateById(any(CarbonPassport.class));
    }

    @Test
    void issueRejectsSecondValidPassportForSameApplication() {
        when(passportMapper.selectCount(any())).thenReturn(1L);

        BizException e = assertThrows(BizException.class, () -> service.issue(1001L, 5641L, "精煤", "ISO 14067",
                new BigDecimal("3842.75"), new BigDecimal("0.1842"), "周司长", 7L));

        assertEquals(409, e.getCode());
        verify(passportMapper, never()).insert(any(CarbonPassport.class));
    }

    @Test
    void issuedPassportCanBeVerifiedByReturnedToken() throws Exception {
        when(passportMapper.insert(any(CarbonPassport.class))).thenAnswer(invocation -> {
            CarbonPassport p = invocation.getArgument(0);
            p.setId(9003L);
            return 1;
        });
        ObjectMapper objectMapper = new ObjectMapper();
        java.util.concurrent.atomic.AtomicReference<SysHashChain> blockRef =
                new java.util.concurrent.atomic.AtomicReference<>();
        when(hashChain.append(eq("PASSPORT"), eq(9003L), anyString(), anyMap(), eq(7L)))
                .thenAnswer(invocation -> {
                    Map<String, Object> payload = invocation.getArgument(3);
                    String json = objectMapper.writeValueAsString(new TreeMap<>(payload));
                    SysHashChain block = new SysHashChain();
                    block.setBlockSeq(503L);
                    block.setPrevHash("0".repeat(64));
                    block.setPayloadJson(json);
                    block.setDataHash(Sha256Util.hex(SALT + block.getPrevHash()
                            + Sha256Util.hex(json + SALT)));
                    blockRef.set(block);
                    return block;
                });

        Map<String, Object> issued = service.issue(1001L, 5641L, "精煤", "ISO 14067",
                new BigDecimal("3842.75"), new BigDecimal("0.1842"), "周司长", 7L);

        ArgumentCaptor<CarbonPassport> updateCaptor = ArgumentCaptor.forClass(CarbonPassport.class);
        verify(passportMapper).updateById(updateCaptor.capture());
        CarbonPassport saved = updateCaptor.getValue();

        when(passportMapper.selectOne(any())).thenReturn(saved);
        when(orgMapper.selectById(1001L)).thenReturn(org());
        when(hashChain.listByBiz("PASSPORT", 9003L)).thenReturn(List.of(blockRef.get()));

        Map<String, Object> verified = service.verify((String) issued.get("verifyToken"));

        assertEquals("VERIFIED", verified.get("status"));
        assertEquals("VERIFIED", verified.get("chainStatus"));
        assertEquals("VALID", verified.get("passportStatus"));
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
