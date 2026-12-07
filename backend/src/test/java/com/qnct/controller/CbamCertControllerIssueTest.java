package com.qnct.controller;

import com.qnct.common.Result;
import com.qnct.entity.CbamCertificate;
import com.qnct.entity.SysHashChain;
import com.qnct.mapper.CbamCertificateMapper;
import com.qnct.security.LoginUser;
import com.qnct.service.FileService;
import com.qnct.service.HashChainService;
import com.qnct.controller.national.CbamCertController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 签发链路测试：证书文件 SHA-256 必须同时写入证书 verify_hash、哈希链 payload.
 */
@ExtendWith(MockitoExtension.class)
class CbamCertControllerIssueTest {

    private static final String FILE_SHA = "c".repeat(64);
    private static final long CERT_ID = 77L;
    private static final long FILE_ID = 88L;
    private static final long ORG_ID = 1001L;
    private static final long USER_ID = 9L;

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private CbamCertificateMapper mapper;
    @Mock
    private FileService files;
    @Mock
    private HashChainService hashChain;

    private CbamCertController controller;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(USER_ID, "national", "国家管理员", "national",
                1L, "国家中心", "ROLE_NATIONAL", "ALL");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        controller = new CbamCertController(jdbc, mapper, files, hashChain);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void issueUsesCertificateFileShaAsVerifyHash() {
        stubReportAndCertPipeline();
        when(jdbc.queryForObject(contains("FROM cbam_cert_sequence"), eq(Long.class), eq("2026-001001")))
                .thenReturn(1L);

        Result<Map<String, Object>> result = controller.issue(
                Map.of("reportId", 1L, "productName", "钢坯", "cnCode", "7206900000"));

        assertEquals(0, result.getCode());
        assertNotNull(result.getData());
        assertEquals(FILE_SHA, result.getData().get("verifyHash"));
        assertEquals(FILE_SHA, result.getData().get("sha256"));

        ArgumentCaptor<CbamCertificate> certCaptor = ArgumentCaptor.forClass(CbamCertificate.class);
        verify(mapper).insert(certCaptor.capture());
        assertEquals(FILE_SHA, certCaptor.getValue().getVerifyHash());
        assertEquals(FILE_ID, certCaptor.getValue().getPdfFileId());

        verify(jdbc).update(contains("SET pdf_file_id=?, verify_hash=?"), eq(FILE_ID), eq(FILE_SHA), eq(CERT_ID));

        // ISSUE-28：证书编号必须来自 (年度, 企业) 序列表，而不是并发下会读到旧快照的 SELECT MAX
        verify(jdbc).update(contains("UPDATE cbam_cert_sequence SET next_seq = next_seq + 1"),
                eq("2026-001001"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(hashChain).append(eq("CBAM_CERT"), eq(CERT_ID), anyString(), payloadCaptor.capture(), eq(USER_ID));
        assertEquals(FILE_SHA, payloadCaptor.getValue().get("sha256"));
        assertEquals(FILE_SHA, payloadCaptor.getValue().get("verifyHash"));
    }

    /**
     * ISSUE-28 回归：某企业首次签发时序列行不存在，必须以历史 MAX(流水)+1 初始化，
     * 且初始化后再加锁取号，不能沿用旧快照。
     */
    @Test
    void issueSeedsSequenceFromLegacyCertsOnFirstUse() {
        stubReportAndCertPipeline();
        when(jdbc.queryForObject(eq("SELECT next_seq FROM cbam_cert_sequence WHERE seq_key=?"),
                eq(Long.class), eq("2026-001001")))
                .thenThrow(new EmptyResultDataAccessException(1));
        when(jdbc.queryForObject(contains("COALESCE(MAX(CAST(SUBSTRING_INDEX"),
                eq(Long.class), any(Object[].class)))
                .thenReturn(5L);
        when(jdbc.queryForObject(contains("FOR UPDATE"), eq(Long.class), eq("2026-001001")))
                .thenReturn(5L);

        Result<Map<String, Object>> result = controller.issue(Map.of("reportId", 1L));

        assertEquals(0, result.getCode());
        assertEquals("CBAM-2026-001001-000005", result.getData().get("certNo"));
        verify(jdbc).update(contains("INSERT INTO cbam_cert_sequence"), eq("2026-001001"), eq(5L));
        verify(jdbc).update(contains("UPDATE cbam_cert_sequence SET next_seq = next_seq + 1"),
                eq("2026-001001"));
    }

    private void stubReportAndCertPipeline() {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("period_year", 2026);
        report.put("org_id", ORG_ID);
        report.put("org_name", "测试企业");
        report.put("purchased_co2e", new BigDecimal("4500"));
        report.put("eua_price_eur", new BigDecimal("87.27"));
        report.put("conclusion", "PASS");

        when(jdbc.queryForList(contains("FROM cbam_verification_report WHERE id=?"), eq(1L)))
                .thenReturn(List.of(report));
        when(jdbc.queryForObject(contains("COUNT(*) FROM cbam_certificate WHERE report_id"),
                eq(Long.class), eq(1L))).thenReturn(0L);
        when(jdbc.queryForObject(contains("SELECT id FROM sys_org WHERE id=?"),
                eq(Long.class), eq(ORG_ID))).thenReturn(ORG_ID);
        doAnswer(invocation -> {
            CbamCertificate cert = invocation.getArgument(0);
            cert.setId(CERT_ID);
            return 1;
        }).when(mapper).insert(any(CbamCertificate.class));
        when(files.store(eq("CBAM_CERT"), eq(CERT_ID), anyString(), eq("html"),
                any(byte[].class), eq(ORG_ID), eq(USER_ID)))
                .thenReturn(new FileService.Stored(FILE_ID, "cert.html", "/tmp/cert.html", 123, FILE_SHA));

        SysHashChain block = new SysHashChain();
        block.setBlockSeq(500L);
        block.setDataHash("chain-data-hash");
        when(hashChain.append(eq("CBAM_CERT"), eq(CERT_ID), anyString(), anyMap(), eq(USER_ID)))
                .thenReturn(block);
    }
}
