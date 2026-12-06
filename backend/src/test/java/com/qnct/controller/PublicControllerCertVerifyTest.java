package com.qnct.controller;

import com.qnct.common.BizException;
import com.qnct.config.RateLimitStore;
import com.qnct.service.PassportService;
import com.qnct.service.impl.HashChainServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 接口级测试：CBAM 证书公开验真（编号 + 验真码 → 返回证书文件 SHA-256）。
 */
@ExtendWith(MockitoExtension.class)
class PublicControllerCertVerifyTest {

    private static final String CERT_NO = "CBAM-2026-001001-000001";
    private static final String CODE = "ABC123";
    private static final String FILE_SHA = "a".repeat(64);
    private static final long ORG_ID = 1001L;
    private static final int YEAR = 2026;

    @Mock
    private PassportService passportService;
    @Mock
    private HashChainServiceImpl hashChain;
    @Mock
    private JdbcTemplate jdbc;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(
                new PublicController(passportService, hashChain, jdbc, new RateLimitStore(null))).build();
    }

    private Map<String, Object> certRow(String status, String fileSha) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", 1L);
        row.put("cert_no", CERT_NO);
        row.put("org_id", ORG_ID);
        row.put("org_name", "贵州黔能矿业有限责任公司");
        row.put("period_year", YEAR);
        row.put("volume_co2e", new BigDecimal("4500"));
        row.put("status", status);
        row.put("issue_time", null);
        row.put("verify_hash", FILE_SHA);
        row.put("verify_code", CODE);
        row.put("revoke_reason", null);
        row.put("file_sha256", fileSha);
        return row;
    }

    private void stubCert(String status, String fileSha) {
        when(jdbc.queryForList(contains("FROM cbam_certificate"), eq(CERT_NO)))
                .thenReturn(List.of(certRow(status, fileSha)));
        when(jdbc.queryForObject(contains("FROM sys_hash_chain"), eq(Long.class), any(Object[].class)))
                .thenReturn(469L);
    }

    @Test
    void certAttemptLimitUsesSharedStore() {
        RateLimitStore store = mock(RateLimitStore.class);
        when(store.tryConsume(contains("cert-verify:"), eq(10), eq(600L))).thenReturn(false);
        PublicController controller = new PublicController(passportService, hashChain, jdbc, store);

        BizException error = assertThrows(BizException.class,
                () -> controller.verifyCert(CERT_NO, CODE));

        assertEquals(429, error.getCode());
    }

    @Test
    void correctCodeVerifiesAndReturnsFileSha256() throws Exception {
        stubCert("ISSUED", FILE_SHA);
        mvc.perform(get("/api/v1/public/verify/cert").param("certNo", CERT_NO).param("code", CODE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.found").value(true))
                .andExpect(jsonPath("$.data.valid").value(true))
                .andExpect(jsonPath("$.data.verifyHash").value(FILE_SHA))
                .andExpect(jsonPath("$.data.blockSeq").value(469));
    }

    @Test
    void wrongCodeFailsVerification() throws Exception {
        stubCert("ISSUED", FILE_SHA);
        mvc.perform(get("/api/v1/public/verify/cert").param("certNo", CERT_NO).param("code", "ZZZ999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.valid").value(false))
                .andExpect(jsonPath("$.data.message").value(containsString("验真码不匹配")));
    }

    @Test
    void revokedCertificateFailsVerification() throws Exception {
        stubCert("REVOKED", FILE_SHA);
        mvc.perform(get("/api/v1/public/verify/cert").param("certNo", CERT_NO).param("code", CODE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.found").value(true))
                .andExpect(jsonPath("$.data.valid").value(false))
                .andExpect(jsonPath("$.data.message").value(containsString("吊销")));
    }

    @Test
    void unknownCertificateReturnsNotFoundFlag() throws Exception {
        when(jdbc.queryForList(contains("FROM cbam_certificate"), eq("CBAM-2099-000000-000000")))
                .thenReturn(List.of());
        mvc.perform(get("/api/v1/public/verify/cert").param("certNo", "CBAM-2099-000000-000000").param("code", CODE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.found").value(false));
    }

    @Test
    void hashMismatchFailsVerification() throws Exception {
        stubCert("ISSUED", "b".repeat(64));
        mvc.perform(get("/api/v1/public/verify/cert").param("certNo", CERT_NO).param("code", CODE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.valid").value(false))
                .andExpect(jsonPath("$.data.message").value(containsString("哈希")));
    }

    @Test
    void legacyCertificateWithoutFileShaStillVerifies() throws Exception {
        stubCert("ISSUED", null);
        mvc.perform(get("/api/v1/public/verify/cert").param("certNo", CERT_NO).param("code", CODE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.valid").value(true))
                .andExpect(jsonPath("$.data.verifyHash").value(FILE_SHA));
    }
}
