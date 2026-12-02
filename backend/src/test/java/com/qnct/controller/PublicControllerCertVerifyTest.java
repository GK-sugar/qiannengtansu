package com.qnct.controller;

import com.qnct.service.PassportService;
import com.qnct.service.impl.HashChainServiceImpl;
import com.qnct.util.Sha256Util;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 接口级测试：CBAM 证书公开验真（编号 + 验真码 → 复算 verify_hash）。
 */
@ExtendWith(MockitoExtension.class)
class PublicControllerCertVerifyTest {

    private static final String CERT_NO = "CBAM-2026-001001-000001";
    private static final String CODE = "ABC123";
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
        mvc = MockMvcBuilders.standaloneSetup(new PublicController(passportService, hashChain, jdbc)).build();
    }

    private Map<String, Object> certRow(String status) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", 1L);
        row.put("cert_no", CERT_NO);
        row.put("org_id", ORG_ID);
        row.put("org_name", "贵州黔能矿业有限责任公司");
        row.put("period_year", YEAR);
        row.put("volume_co2e", new BigDecimal("4500"));
        row.put("status", status);
        row.put("issue_time", null);
        row.put("verify_hash", Sha256Util.hex(CERT_NO + "|" + CODE + "|" + YEAR + "|" + ORG_ID + "|CBAM"));
        row.put("verify_code", CODE);
        row.put("revoke_reason", null);
        return row;
    }

    private void stubCert(String status) {
        when(jdbc.queryForList(contains("FROM cbam_certificate"), eq(CERT_NO)))
                .thenReturn(List.of(certRow(status)));
        when(jdbc.queryForObject(contains("FROM sys_hash_chain"), eq(Long.class), any(Object[].class)))
                .thenReturn(469L);
    }

    @Test
    void correctCodeVerifies() throws Exception {
        stubCert("ISSUED");
        mvc.perform(get("/api/v1/public/verify/cert").param("certNo", CERT_NO).param("code", CODE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.found").value(true))
                .andExpect(jsonPath("$.data.valid").value(true))
                .andExpect(jsonPath("$.data.blockSeq").value(469));
    }

    @Test
    void wrongCodeFailsVerification() throws Exception {
        stubCert("ISSUED");
        mvc.perform(get("/api/v1/public/verify/cert").param("certNo", CERT_NO).param("code", "ZZZ999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.valid").value(false));
    }

    @Test
    void revokedCertificateFailsVerification() throws Exception {
        stubCert("REVOKED");
        mvc.perform(get("/api/v1/public/verify/cert").param("certNo", CERT_NO).param("code", CODE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.found").value(true))
                .andExpect(jsonPath("$.data.valid").value(false))
                .andExpect(jsonPath("$.data.message").value(org.hamcrest.Matchers.containsString("吊销")));
    }

    @Test
    void unknownCertificateReturnsNotFoundFlag() throws Exception {
        when(jdbc.queryForList(contains("FROM cbam_certificate"), eq("CBAM-2099-000000-000000")))
                .thenReturn(List.of());
        mvc.perform(get("/api/v1/public/verify/cert").param("certNo", "CBAM-2099-000000-000000").param("code", CODE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.found").value(false));
    }
}
