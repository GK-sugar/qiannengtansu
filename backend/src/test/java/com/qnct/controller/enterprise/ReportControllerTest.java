package com.qnct.controller.enterprise;

import com.qnct.common.Result;
import com.qnct.dto.ReportDownloadRequest;
import com.qnct.entity.EntActivityData;
import com.qnct.entity.SysHashChain;
import com.qnct.mapper.CarbonReportMapper;
import com.qnct.mapper.EntActivityDataMapper;
import com.qnct.security.LoginUser;
import com.qnct.service.FileService;
import com.qnct.service.HashChainService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReportControllerTest {

    private static final long ORG_ID = 1001L;
    private static final long USER_ID = 4L;
    private static final long PRODUCT_ID = 2002L;

    @Mock
    private EntActivityDataMapper activityMapper;
    @Mock
    private CarbonReportMapper reportMapper;
    @Mock
    private FileService files;
    @Mock
    private HashChainService hashChain;
    @Mock
    private JdbcTemplate jdbc;

    private ReportController controller;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(USER_ID, "enterprise", "王矿长", "enterprise",
                ORG_ID, "贵州黔能矿业", "ROLE_ENTERPRISE", "SELF");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        controller = new ReportController(activityMapper, reportMapper, files, hashChain, jdbc);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void downloadRejectsMissingProduct() {
        Result<Map<String, Object>> result = controller.download(
                new ReportDownloadRequest("2026-10", null, new BigDecimal("60000"), "t"));

        assertEquals(400, result.getCode());
        verify(files, never()).store(any(), any(), any(), any(), any(), any(), any());
        verify(jdbc, never()).update(contains("INSERT INTO carbon_report"), any(), any(), any(), any(),
                any(), any(), any(), any(), any(), any());
    }

    @Test
    void downloadRejectsNonPositiveOutput() {
        Result<Map<String, Object>> result = controller.download(
                new ReportDownloadRequest("2026-10", PRODUCT_ID, BigDecimal.ZERO, "t"));

        assertEquals(400, result.getCode());
        verify(files, never()).store(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void downloadRejectsForeignProduct() {
        when(jdbc.queryForList(contains("FROM ent_product"), eq(PRODUCT_ID), eq(ORG_ID)))
                .thenReturn(List.of());

        Result<Map<String, Object>> result = controller.download(
                new ReportDownloadRequest("2026-10", PRODUCT_ID, new BigDecimal("60000"), "t"));

        assertEquals(400, result.getCode());
        verify(activityMapper, never()).selectList(any());
        verify(files, never()).store(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void downloadRejectsPeriodWithoutActivityData() {
        mockProduct();
        when(activityMapper.selectList(any())).thenReturn(List.of());
        when(jdbc.queryForList(contains("FROM ent_activity_data a"), eq(ORG_ID), eq("2026-10")))
                .thenReturn(List.of(Map.of("id", 2001, "product_name", "原煤")));

        Result<Map<String, Object>> result = controller.download(
                new ReportDownloadRequest("2026-10", PRODUCT_ID, new BigDecimal("60000"), "t"));

        assertEquals(400, result.getCode());
        assertTrue(result.getMsg().contains("原煤"), result.getMsg());
        verify(files, never()).store(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void downloadRejectsPeriodWithoutAnyActivityData() {
        mockProduct();
        when(activityMapper.selectList(any())).thenReturn(List.of());

        Result<Map<String, Object>> result = controller.download(
                new ReportDownloadRequest("2026-10", PRODUCT_ID, new BigDecimal("60000"), "t"));

        assertEquals(400, result.getCode());
        assertTrue(result.getMsg().contains("当前核算期没有可用于生成报告的活动数据"), result.getMsg());
        verify(files, never()).store(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void downloadArchivesProductWithF5Intensity() {
        mockProduct();
        when(activityMapper.selectList(any())).thenReturn(List.of(
                row("2026-10", "1", "1000000"),
                row("2026-10", "2", "2000000"),
                row("2026-10", "2", "500000", 2001L),
                row("2026-09", "1", "9999999")));
        String sha = "a".repeat(64);
        when(files.store(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new FileService.Stored(9001L, "report.html", "/data/report.html", 1024L, sha));
        SysHashChain block = new SysHashChain();
        block.setBlockSeq(12L);
        block.setDataHash("chain-hash");
        when(hashChain.append(any(), any(), any(), any(), any())).thenReturn(block);
        when(jdbc.update(contains("ON DUPLICATE KEY UPDATE"), any(), any(), any(), any(),
                any(), any(), any(), any(), any(), any())).thenReturn(1);

        Result<Map<String, Object>> result = controller.download(
                new ReportDownloadRequest("2026-10", PRODUCT_ID, new BigDecimal("60000"), "t"));

        assertEquals(0, result.getCode());
        assertEquals(PRODUCT_ID, result.getData().get("productId"));
        assertEquals(new BigDecimal("50.000000"), result.getData().get("intensity"));
        assertEquals(2, result.getData().get("rows"));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(sql.capture(),
                argThat(v -> String.valueOf(v).startsWith("QR-2026-10-P2002-")),
                eq(ORG_ID),
                eq(PRODUCT_ID),
                argThat(v -> String.valueOf(v).contains("精煤") && String.valueOf(v).contains("2026-10")),
                eq("2026-10"),
                argThat(v -> new BigDecimal(v.toString()).compareTo(new BigDecimal("3000000")) == 0),
                argThat(v -> new BigDecimal(v.toString()).compareTo(new BigDecimal("50.000000")) == 0),
                eq(9001L),
                eq(sha),
                eq(USER_ID));

        long placeholders = sql.getValue().chars().filter(ch -> ch == '?').count();
        assertEquals(10, placeholders, "归档 SQL 必须有 10 个占位符，避免再次列值错位");
        assertTrue(sql.getValue().contains("product_id"));
        assertTrue(sql.getValue().contains("intensity"));
    }

    private void mockProduct() {
        when(jdbc.queryForList(contains("FROM ent_product"), eq(PRODUCT_ID), eq(ORG_ID)))
                .thenReturn(List.of(Map.of(
                        "id", PRODUCT_ID,
                        "product_name", "精煤（洗选产品）",
                        "function_unit", "1t")));
    }

    private EntActivityData row(String period, String scope, String emission) {
        return row(period, scope, emission, PRODUCT_ID);
    }

    private EntActivityData row(String period, String scope, String emission, Long productId) {
        EntActivityData row = new EntActivityData();
        row.setOrgId(ORG_ID);
        row.setProductId(productId);
        row.setPeriod(period);
        row.setScope(scope);
        row.setActivityName("电力（外购）");
        row.setQuantity(new BigDecimal("100"));
        row.setUnit("万kWh");
        row.setFactorValue(new BigDecimal("5703"));
        row.setEmissionCo2e(new BigDecimal(emission));
        return row;
    }
}
