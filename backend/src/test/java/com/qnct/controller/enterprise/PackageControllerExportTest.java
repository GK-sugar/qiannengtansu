package com.qnct.controller.enterprise;

import com.qnct.common.Result;
import com.qnct.entity.EntActivityData;
import com.qnct.entity.SysHashChain;
import com.qnct.mapper.EntActivityDataMapper;
import com.qnct.security.LoginUser;
import com.qnct.service.FileService;
import com.qnct.service.HashChainService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PackageControllerExportTest {

    private static final long ORG_ID = 1001L;
    private static final long USER_ID = 4L;

    @Mock
    private HashChainService hashChain;
    @Mock
    private FileService files;
    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private EntActivityDataMapper activityMapper;

    private PackageController controller;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(USER_ID, "enterprise", "王矿长", "enterprise",
                ORG_ID, "贵州黔能矿业", "ROLE_ENTERPRISE", "ORG");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        controller = new PackageController(hashChain, files, jdbc, activityMapper);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void rejectsInvalidPeriod() {
        Result<Map<String, Object>> result = controller.export(
                Map.of("period", "bad", "tpl", "cbam"));

        assertEquals(400, result.getCode());
        verifyNoInteractions(activityMapper, files, hashChain);
    }

    @Test
    void rejectsPeriodWithoutActivityData() {
        when(activityMapper.selectList(any())).thenReturn(List.of());

        Result<Map<String, Object>> result = controller.export(
                Map.of("period", "2026-10", "tpl", "cbam"));

        assertEquals(400, result.getCode());
        verifyNoInteractions(files, hashChain);
    }

    @Test
    void repeatedExportReturnsExistingPackageWithoutRegenerating() {
        when(jdbc.queryForList(contains("FROM data_package p"), eq(ORG_ID), eq("2026-10"), eq("CBAM")))
                .thenReturn(List.of(Map.of(
                        "id", 555L, "package_no", "PKG-CBAM-2026-10-1",
                        "hash", "hash", "fileId", 88L, "file", "/files/pkg.csv",
                        "name", "pkg.csv", "sha256", "sha", "size", 123L,
                        "items", 2L, "blockSeq", 3L)));

        Result<Map<String, Object>> result = controller.export(
                Map.of("period", "2026-10", "tpl", "cbam"));

        assertEquals(0, result.getCode());
        assertEquals(true, result.getData().get("reused"));
        assertEquals(555L, result.getData().get("packageId"));
        assertEquals(2L, result.getData().get("items"));
        verifyNoInteractions(activityMapper, files, hashChain);
    }

    @Test
    void exportWritesPackageItemsForIncludedActivities() {
        when(activityMapper.selectList(any())).thenReturn(List.of(
                row(3001L, "电力（外购）"), row(3002L, "原煤")));
        when(files.store(eq("PACKAGE"), isNull(), anyString(), eq("csv"),
                any(byte[].class), eq(ORG_ID), eq(USER_ID)))
                .thenReturn(new FileService.Stored(88L, "CBAM-2026-10.csv",
                        "/files/cbam.csv", 123L, "sha256"));
        SysHashChain block = new SysHashChain();
        block.setBlockSeq(3L);
        block.setDataHash("hash-3");
        when(hashChain.append(eq("PACKAGE"), eq(ORG_ID), anyString(), any(), eq(USER_ID)))
                .thenReturn(block);
        when(jdbc.update(any(PreparedStatementCreator.class), any(KeyHolder.class))).thenAnswer(invocation -> {
            KeyHolder keyHolder = invocation.getArgument(1);
            ((GeneratedKeyHolder) keyHolder).getKeyList().add(Map.<String, Object>of("GENERATED_KEY", 777L));
            return 1;
        });

        Result<Map<String, Object>> result = controller.export(
                Map.of("period", "2026-10", "tpl", "cbam"));

        assertEquals(0, result.getCode());
        assertEquals(777L, result.getData().get("packageId"));
        assertEquals(2, result.getData().get("items"));
        verify(jdbc).update(contains("INSERT INTO data_package_item"),
                eq(777L), eq("ACTIVITY"), eq("电力（外购）"), eq("ent_activity_data"), eq(3001L));
        verify(jdbc).update(contains("INSERT INTO data_package_item"),
                eq(777L), eq("ACTIVITY"), eq("原煤"), eq("ent_activity_data"), eq(3002L));
    }

    private EntActivityData row(long id, String activityName) {
        EntActivityData row = new EntActivityData();
        row.setId(id);
        row.setOrgId(ORG_ID);
        row.setProductId(2002L);
        row.setPeriod("2026-10");
        row.setPeriodType("MONTH");
        row.setActivityType("ENERGY");
        row.setActivityName(activityName);
        row.setQuantity(new BigDecimal("100"));
        row.setUnit("t");
        row.setFactorValue(new BigDecimal("2"));
        row.setEmissionCo2e(new BigDecimal("200"));
        row.setScope("1");
        row.setDataSource("MANUAL");
        return row;
    }
}
