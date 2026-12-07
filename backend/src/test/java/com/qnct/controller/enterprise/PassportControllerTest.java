package com.qnct.controller.enterprise;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.entity.CarbonPassport;
import com.qnct.mapper.CarbonPassportMapper;
import com.qnct.security.LoginUser;
import com.qnct.service.PassportService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 企业护照申请回归测试：
 *   - 申请写 passport_application，不写 carbon_passport；
 *   - 产品名/标准快照与 apply_type 映射正确；
 *   - 提交只允许 DRAFT → PENDING_GOV。
 */
@ExtendWith(MockitoExtension.class)
class PassportControllerTest {

    private static final long USER_ID = 4L;
    private static final long ORG_ID = 1001L;
    private static final long PRODUCT_ID = 2002L;

    @Mock
    private CarbonPassportMapper passportMapper;
    @Mock
    private PassportService passportService;
    @Mock
    private JdbcTemplate jdbc;

    private PassportController controller;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(USER_ID, "enterprise", "王总", "enterprise",
                ORG_ID, "贵州黔能矿业有限责任公司", "ROLE_ENTERPRISE", "ORG");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        controller = new PassportController(passportMapper, passportService, jdbc);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void applicationsIncludePeriodAndAttachments() {
        java.util.Map<String, Object> appRow = new java.util.HashMap<>();
        appRow.put("applicationId", 5651L);
        appRow.put("no", "SQ-2026-5651");
        appRow.put("product", "精煤");
        appRow.put("standard", "ISO 14067");
        appRow.put("status", "PENDING_GOV");
        appRow.put("period", "2026-10");
        appRow.put("dataPackageId", 5461L);
        appRow.put("packageHasFile", 1);
        appRow.put("packageFileId", 88L);
        appRow.put("packageFileName", "package.csv");
        appRow.put("packageFileSha", "sha256");
        appRow.put("packageFileSize", 123);
        when(jdbc.queryForList(contains("FROM passport_application a"), eq(ORG_ID)))
                .thenReturn(List.of(appRow));
        when(passportMapper.selectList(any())).thenReturn(List.of());
        when(jdbc.queryForList(contains("FROM ent_evidence_chain"), eq(ORG_ID), eq(ORG_ID)))
                .thenReturn(List.of(Map.of("applicationId", 5651L, "fileId", 99L,
                        "fileName", "invoice.pdf", "hash", "h", "fileSize", 55)));

        Result<List<Map<String, Object>>> result = controller.applications();

        Map<String, Object> row = result.getData().get(0);
        assertEquals("2026-10", row.get("period"));
        assertEquals(5461L, row.get("dataPackageId"));
        assertEquals(true, row.get("packageHasFile"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> attachments = (List<Map<String, Object>>) row.get("attachments");
        assertEquals(2, attachments.size());
        assertEquals("PACKAGE", attachments.get(0).get("type"));
        assertEquals(88L, attachments.get(0).get("fileId"));
        assertEquals("EVIDENCE", attachments.get(1).get("type"));
        assertEquals(99L, attachments.get(1).get("fileId"));
    }

    @Test
    void applicationsReturnEmptyAttachmentsWhenNone() {
        when(jdbc.queryForList(contains("FROM passport_application a"), eq(ORG_ID))).thenReturn(List.of(Map.of(
                "applicationId", 5651L, "no", "SQ-2026-5651", "product", "精煤",
                "standard", "ISO 14067", "status", "DRAFT", "period", "2026-10")));
        when(passportMapper.selectList(any())).thenReturn(List.of());
        when(jdbc.queryForList(contains("FROM ent_evidence_chain"), eq(ORG_ID), eq(ORG_ID)))
                .thenReturn(List.of());

        Result<List<Map<String, Object>>> result = controller.applications();

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> attachments =
                (List<Map<String, Object>>) result.getData().get(0).get("attachments");
        assertEquals(true, attachments.isEmpty());
    }

    @Test
    void createProductThenApplySucceedsForNewEnterprise() {
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM ent_product"), eq(Long.class),
                eq(ORG_ID), eq("新产品"))).thenReturn(0L);
        when(jdbc.queryForObject(contains("SELECT LAST_INSERT_ID()"), eq(Long.class)))
                .thenReturn(2050L, 5651L);
        when(jdbc.update(contains("INSERT INTO ent_product"), any(Object[].class))).thenReturn(1);
        when(jdbc.queryForList(contains("FROM ent_product"), eq(Long.class), eq(ORG_ID), eq("新产品")))
                .thenReturn(List.of(2050L));
        when(jdbc.update(contains("INSERT INTO passport_application"), any(Object[].class))).thenReturn(1);

        Result<Map<String, Object>> created = controller.createProduct(
                Map.of("productName", "新产品", "functionUnit", "1 t"));
        assertEquals(0, created.getCode());
        assertEquals(2050L, created.getData().get("id"));
        assertEquals("ENABLED", created.getData().get("status"));

        Result<Map<String, Object>> applied = controller.apply(
                Map.of("product", "新产品", "standard", "ISO 14067"));
        assertEquals(0, applied.getCode());
        assertEquals("SQ-2026-5651", applied.getData().get("no"));
        verify(jdbc).update(contains("INSERT INTO ent_product"), any(Object[].class));
        verify(jdbc).update(contains("INSERT INTO passport_application"), any(Object[].class));
    }

    @Test
    void createProductRejectsDuplicateName() {
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM ent_product"), eq(Long.class),
                eq(ORG_ID), eq("精煤"))).thenReturn(1L);

        Result<Map<String, Object>> result = controller.createProduct(Map.of("productName", "精煤"));

        assertEquals(409, result.getCode());
        verify(jdbc, never()).update(contains("INSERT INTO ent_product"), any(Object[].class));
    }

    @Test
    void createProductRejectsBlankName() {
        Result<Map<String, Object>> result = controller.createProduct(Map.of("productName", "  "));

        assertEquals(400, result.getCode());
        verify(jdbc, never()).update(contains("INSERT INTO ent_product"), any(Object[].class));
    }

    @Test
    void applyLinksLatestReceivablePackage() {
        when(jdbc.queryForList(contains("FROM ent_product"), eq(Long.class), eq(ORG_ID), eq("精煤")))
                .thenReturn(List.of(PRODUCT_ID));
        when(jdbc.queryForList(contains("FROM data_package"), eq(Long.class), eq(ORG_ID)))
                .thenReturn(List.of(5401L));
        when(jdbc.queryForObject(contains("SELECT LAST_INSERT_ID()"), eq(Long.class))).thenReturn(5651L);
        AtomicReference<Object[]> insertArgs = new AtomicReference<>();
        when(jdbc.update(contains("INSERT INTO passport_application"), any(Object[].class)))
                .thenAnswer(invocation -> {
                    Object[] raw = invocation.getArguments();
                    insertArgs.set(raw.length == 2 && raw[1] instanceof Object[]
                            ? (Object[]) raw[1]
                            : java.util.Arrays.copyOfRange(raw, 1, raw.length));
                    return 1;
                });

        Result<Map<String, Object>> result = controller.apply(
                Map.of("product", "精煤", "standard", "ISO 14067"));

        assertEquals(0, result.getCode());
        assertEquals(5401L, result.getData().get("dataPackageId"));
        assertEquals(5401L, insertArgs.get()[3]);
    }

    @Test
    void applyAutoSelectsNewestPackageWithFile() {
        when(jdbc.queryForList(contains("FROM ent_product"), eq(Long.class), eq(ORG_ID), eq("精煤")))
                .thenReturn(List.of(PRODUCT_ID));
        when(jdbc.queryForList(contains("FROM data_package"), eq(Long.class), eq(ORG_ID)))
                .thenReturn(List.of(5461L));
        when(jdbc.queryForObject(contains("SELECT LAST_INSERT_ID()"), eq(Long.class))).thenReturn(5651L);
        when(jdbc.update(contains("INSERT INTO passport_application"), any(Object[].class))).thenReturn(1);

        Result<Map<String, Object>> result = controller.apply(
                Map.of("product", "精煤", "standard", "ISO 14067"));

        assertEquals(0, result.getCode());
        assertEquals(5461L, result.getData().get("dataPackageId"));
        // 默认关联不能再让“产品匹配优先”压过“有文件 + 最新”
        verify(jdbc).queryForList(contains("ORDER BY (package_file_id IS NULL), create_time DESC"),
                eq(Long.class), eq(ORG_ID));
        verify(jdbc, never()).queryForList(contains("CASE WHEN product_id=?"),
                eq(Long.class), eq(ORG_ID), any());
    }

    @Test
    void dataPackagesReturnFileFlagAndFilterByProduct() {
        java.util.Map<String, Object> withFile = new java.util.HashMap<>(Map.of(
                "id", 5461L, "no", "PKG-CBAM-2026-07", "period", "2026-07", "status", "SUBMITTED",
                "productId", PRODUCT_ID, "hasFile", 1, "items", 6L));
        java.util.Map<String, Object> noFile = new java.util.HashMap<>(Map.of(
                "id", 5459L, "no", "PKG-CBAM-2026-10", "period", "2026-10", "status", "SUBMITTED",
                "productId", 9999L, "hasFile", 0, "items", 0L));
        java.util.Map<String, Object> unassigned = new java.util.HashMap<>(Map.of(
                "id", 5462L, "no", "PKG-CBAM-2026-08", "period", "2026-08", "status", "SUBMITTED",
                "hasFile", 1, "items", 3L));
        when(jdbc.queryForList(contains("FROM data_package p"), eq(ORG_ID)))
                .thenReturn(List.of(withFile, noFile, unassigned));
        when(jdbc.queryForList(contains("FROM ent_product"), eq(Long.class), eq(ORG_ID), eq("精煤")))
                .thenReturn(List.of(PRODUCT_ID));

        Result<List<Map<String, Object>>> result = controller.dataPackages("精煤");

        assertEquals(2, result.getData().size());
        assertEquals(5461L, result.getData().get(0).get("id"));
        assertEquals(true, result.getData().get(0).get("hasFile"));
        assertEquals(5462L, result.getData().get(1).get("id"));
        assertEquals(true, result.getData().get(1).get("hasFile"));
    }

    @Test
    void applyRejectsForeignDataPackage() {
        when(jdbc.queryForList(contains("FROM ent_product"), eq(Long.class), eq(ORG_ID), eq("精煤")))
                .thenReturn(List.of(PRODUCT_ID));
        when(jdbc.queryForList(contains("FROM data_package"), eq(Long.class), eq(5401L), eq(ORG_ID)))
                .thenReturn(List.of());

        BizException error = assertThrows(BizException.class, () -> controller.apply(
                Map.of("product", "精煤", "standard", "ISO 14067", "dataPackageId", "5401")));

        assertEquals(400, error.getCode());
        verify(jdbc, never()).update(contains("INSERT INTO passport_application"), any(Object[].class));
    }

    @Test
    void applyCreatesDraftApplicationWithoutPassport() {
        when(jdbc.queryForList(contains("FROM ent_product"), eq(Long.class), eq(ORG_ID), eq("精煤")))
                .thenReturn(List.of(PRODUCT_ID));
        when(jdbc.queryForObject(contains("SELECT LAST_INSERT_ID()"), eq(Long.class))).thenReturn(5651L);
        AtomicReference<Object[]> insertArgs = new AtomicReference<>();
        when(jdbc.update(contains("INSERT INTO passport_application"), any(Object[].class)))
                .thenAnswer(invocation -> {
                    Object[] raw = invocation.getArguments();
                    insertArgs.set(raw.length == 2 && raw[1] instanceof Object[]
                            ? (Object[]) raw[1]
                            : java.util.Arrays.copyOfRange(raw, 1, raw.length));
                    return 1;
                });

        Result<Map<String, Object>> result = controller.apply(
                Map.of("product", "精煤", "standard", "ISO 14067"));

        assertEquals(0, result.getCode());
        assertEquals("SQ-2026-5651", result.getData().get("no"));
        assertEquals("DRAFT", result.getData().get("status"));

        Object[] args = insertArgs.get();
        assertEquals(8, args.length);
        assertTrue(String.valueOf(args[0]).startsWith("TMP-"));
        assertEquals(ORG_ID, args[1]);
        assertEquals(PRODUCT_ID, args[2]);
        assertNull(args[3]);
        assertEquals("精煤", args[4]);
        assertEquals("CARBON_FOOTPRINT", args[5]);
        assertEquals("ISO 14067", args[6]);
        assertEquals(USER_ID, args[7]);

        verify(jdbc).update(contains("UPDATE passport_application SET application_no=?"),
                eq("SQ-2026-5651"), eq(5651L));
        verify(passportMapper, never()).insert(any(CarbonPassport.class));
    }

    @Test
    void applyRejectsProductNotBelongingToEnterprise() {
        when(jdbc.queryForList(contains("FROM ent_product"), eq(Long.class), eq(ORG_ID), eq("新产品")))
                .thenReturn(List.of());

        Result<Map<String, Object>> result = controller.apply(
                Map.of("product", "新产品", "standard", "EU CBAM"));

        assertEquals(400, result.getCode());
        verify(jdbc, never()).update(contains("INSERT INTO passport_application"), any(Object[].class));
        verify(passportMapper, never()).insert(any(CarbonPassport.class));
    }

    @Test
    void submitMovesDraftToPendingGov() {
        when(jdbc.update(contains("SET status='PENDING_GOV'"), eq("SQ-2026-5651"), eq(ORG_ID)))
                .thenReturn(1);

        Result<Map<String, Object>> result = controller.submit("SQ-2026-5651");

        assertEquals(0, result.getCode());
        assertEquals("PENDING_GOV", result.getData().get("status"));
        assertEquals("SQ-2026-5651", result.getData().get("no"));
    }

    @Test
    void submitUnknownApplicationReturns404() {
        when(jdbc.update(contains("SET status='PENDING_GOV'"), eq("SQ-404"), eq(ORG_ID)))
                .thenReturn(0);
        when(jdbc.queryForList(contains("SELECT status FROM passport_application"),
                eq(String.class), eq("SQ-404"), eq(ORG_ID))).thenReturn(List.of());

        Result<Map<String, Object>> result = controller.submit("SQ-404");

        assertEquals(404, result.getCode());
    }

    @Test
    void submitNonDraftApplicationReturns400() {
        when(jdbc.update(contains("SET status='PENDING_GOV'"), eq("SQ-2026-5651"), eq(ORG_ID)))
                .thenReturn(0);
        when(jdbc.queryForList(contains("SELECT status FROM passport_application"),
                eq(String.class), eq("SQ-2026-5651"), eq(ORG_ID))).thenReturn(List.of("PENDING_GOV"));

        Result<Map<String, Object>> result = controller.submit("SQ-2026-5651");

        assertEquals(400, result.getCode());
    }
}
