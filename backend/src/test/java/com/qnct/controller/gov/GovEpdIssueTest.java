package com.qnct.controller.gov;

import com.qnct.common.Result;
import com.qnct.entity.SysHashChain;
import com.qnct.security.DataScopeContext;
import com.qnct.security.LoginUser;
import com.qnct.service.FileService;
import com.qnct.service.HashChainService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ISSUE-39：EPD 核查通过后必须签发证书文件并上链；未通过或跨市州不得签发。
 */
class GovEpdIssueTest {

    private static final long EPD_ID = 88L;
    private static final long ORG_ID = 1003L;
    private static final long USER_ID = 2L;
    private static final String SHA = "e".repeat(64);

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final FileService files = mock(FileService.class);
    private final HashChainService hashChain = mock(HashChainService.class);
    private final GovVerificationController controller =
            new GovVerificationController(jdbc, files, hashChain);

    @BeforeEach
    void login() {
        LoginUser user = new LoginUser(USER_ID, "gov", "李处长", "gov",
                1L, "贵州省生态环境厅", "ROLE_GOV", "ALL");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        DataScopeContext.clear();
    }

    private Map<String, Object> epd(String status) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", EPD_ID);
        row.put("org_id", ORG_ID);
        row.put("org_name", "贵州磷化集团");
        row.put("city", "贵阳市");
        row.put("epd_status", status);
        row.put("epd_no", "EPD-CN-2026-00088");
        row.put("product_name", "磷酸二铵");
        row.put("functional_unit", "1 t");
        row.put("period", "2026-10");
        row.put("output_qty", new BigDecimal("820000"));
        row.put("total_co2e", new BigDecimal("459200"));
        row.put("per_unit", new BigDecimal("0.56"));
        row.put("standard", "ISO14067");
        row.put("boundary", "摇篮到大门");
        row.put("epd_file_id", null);
        return row;
    }

    @Test
    void verifiedEpdIssuesCertificateAndWritesChain() {
        when(jdbc.queryForList(contains("FROM ent_product_footprint f"), eq(EPD_ID)))
                .thenReturn(List.of(epd("VERIFIED")));
        when(files.store(eq("EPD_CERT"), eq(EPD_ID), anyString(), eq("html"),
                any(byte[].class), eq(ORG_ID), eq(USER_ID)))
                .thenReturn(new FileService.Stored(902L, "epd.html", "/tmp/epd.html", 2048, SHA));
        when(jdbc.update(contains("epd_file_id=?"), eq("EPD-CN-2026-00088"), eq(902L),
                eq(SHA), eq(USER_ID), eq(EPD_ID))).thenReturn(1);
        SysHashChain block = new SysHashChain();
        block.setBlockSeq(611L);
        block.setDataHash("epd-chain-hash");
        when(hashChain.append(eq("EPD_CERT"), eq(EPD_ID), eq("EPD-CN-2026-00088"),
                anyMap(), eq(USER_ID))).thenReturn(block);

        Result<Map<String, Object>> result = controller.epdIssue(EPD_ID);

        assertEquals(0, result.getCode());
        assertEquals(902L, result.getData().get("fileId"));
        assertEquals(SHA, result.getData().get("sha256"));
        assertEquals(611L, result.getData().get("blockSeq"));
        verify(hashChain).append(eq("EPD_CERT"), eq(EPD_ID), eq("EPD-CN-2026-00088"),
                anyMap(), eq(USER_ID));
    }

    @Test
    void declaredEpdCannotBeIssued() {
        when(jdbc.queryForList(contains("FROM ent_product_footprint f"), eq(EPD_ID)))
                .thenReturn(List.of(epd("DECLARED")));

        Result<Map<String, Object>> result = controller.epdIssue(EPD_ID);

        assertEquals(409, result.getCode());
        verify(files, never()).store(anyString(), any(), anyString(), anyString(),
                any(byte[].class), any(), any());
    }

    @Test
    void regionCannotIssueOtherCityEpd() {
        DataScopeContext.set(DataScopeContext.Scope.REGION, 2L, 1L, "gov", "贵阳市");
        Map<String, Object> row = epd("VERIFIED");
        row.put("city", "遵义市");
        when(jdbc.queryForList(contains("FROM ent_product_footprint f"), eq(EPD_ID)))
                .thenReturn(List.of(row));

        Result<Map<String, Object>> result = controller.epdIssue(EPD_ID);

        assertEquals(403, result.getCode());
        verify(files, never()).store(anyString(), any(), anyString(), anyString(),
                any(byte[].class), any(), any());
    }
}
