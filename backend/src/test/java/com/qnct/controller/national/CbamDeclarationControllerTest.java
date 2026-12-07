package com.qnct.controller.national;

import com.qnct.common.Result;
import com.qnct.entity.SysHashChain;
import com.qnct.security.LoginUser;
import com.qnct.service.FileService;
import com.qnct.service.HashChainService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ISSUE-39：CBAM 企业申报提交后，国家级受理必须生成回执文件并上链，驳回必须留原因。
 */
class CbamDeclarationControllerTest {

    private static final long DECL_ID = 31L;
    private static final long ORG_ID = 1005L;
    private static final long USER_ID = 7L;

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final FileService files = mock(FileService.class);
    private final HashChainService hashChain = mock(HashChainService.class);
    private final CbamDeclarationController controller =
            new CbamDeclarationController(jdbc, files, hashChain);

    private Map<String, Object> declaration(String status) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", DECL_ID);
        row.put("org_id", ORG_ID);
        row.put("org_name", "首钢贵阳特殊钢");
        row.put("period_year", 2026);
        row.put("product_name", "钢坯");
        row.put("cn_code", "7206900000");
        row.put("export_qty", new BigDecimal("1200"));
        row.put("embedded_emission", new BigDecimal("4500"));
        row.put("certificate_cost", new BigDecimal("2200.50"));
        row.put("status", status);
        return row;
    }

    private void loginNational() {
        LoginUser user = new LoginUser(USER_ID, "national", "周司长", "national",
                999L, "国家气候中心", "ROLE_NATIONAL", "ALL");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void approveGeneratesReceiptAndWritesChain() {
        loginNational();
        when(jdbc.queryForList(contains("FROM ent_cbam_declaration d"), eq(DECL_ID)))
                .thenReturn(List.of(declaration("SUBMITTED")));
        when(files.store(eq("CBAM_DECL"), eq(DECL_ID), anyString(), eq("html"),
                any(byte[].class), eq(ORG_ID), eq(USER_ID)))
                .thenReturn(new FileService.Stored(901L, "receipt.html", "/tmp/receipt.html",
                        1024, "d".repeat(64)));
        when(jdbc.update(contains("SET status='ACCEPTED'"), any(), any(), any(), any(), any()))
                .thenReturn(1);
        SysHashChain block = new SysHashChain();
        block.setBlockSeq(610L);
        block.setDataHash("chain-hash");
        when(hashChain.append(eq("CBAM_DECL"), eq(DECL_ID), anyString(), anyMap(), eq(USER_ID)))
                .thenReturn(block);

        Result<Map<String, Object>> result = controller.approve(DECL_ID, Map.of("comment", "材料齐全"));

        assertEquals(0, result.getCode());
        assertEquals("ACCEPTED", result.getData().get("status"));
        assertEquals(901L, result.getData().get("receiptFileId"));
        assertEquals(610L, result.getData().get("blockSeq"));
        verify(files).store(eq("CBAM_DECL"), eq(DECL_ID), anyString(), eq("html"),
                any(byte[].class), eq(ORG_ID), eq(USER_ID));
        verify(hashChain).append(eq("CBAM_DECL"), eq(DECL_ID), anyString(), anyMap(), eq(USER_ID));
    }

    @Test
    void approveRejectsNonSubmittedDeclaration() {
        loginNational();
        when(jdbc.queryForList(contains("FROM ent_cbam_declaration d"), eq(DECL_ID)))
                .thenReturn(List.of(declaration("DRAFT")));

        Result<Map<String, Object>> result = controller.approve(DECL_ID, Map.of());

        assertEquals(409, result.getCode());
        verify(files, never()).store(anyString(), any(), anyString(), anyString(),
                any(byte[].class), any(), any());
    }

    @Test
    void rejectRecordsReason() {
        loginNational();
        when(jdbc.queryForList(contains("FROM ent_cbam_declaration d"), eq(DECL_ID)))
                .thenReturn(List.of(declaration("SUBMITTED")));
        when(jdbc.update(contains("SET status='REJECTED'"), eq(USER_ID), eq("数据不完整"), eq(DECL_ID)))
                .thenReturn(1);

        Result<Map<String, Object>> result = controller.reject(DECL_ID, Map.of("reason", "数据不完整"));

        assertEquals(0, result.getCode());
        assertEquals("REJECTED", result.getData().get("status"));
        assertNotNull(result.getData().get("reason"));
        verify(jdbc).update(contains("SET status='REJECTED'"), eq(USER_ID), eq("数据不完整"), eq(DECL_ID));
    }
}
