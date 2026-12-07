package com.qnct.controller.enterprise;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.entity.EntActivityData;
import com.qnct.mapper.EntActivityDataMapper;
import com.qnct.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EnergyDataControllerTest {

    private static final long ORG_ID = 1001L;
    private static final long USER_ID = 4L;
    private static final long PRODUCT_ID = 2002L;

    @Mock
    private EntActivityDataMapper mapper;
    @Mock
    private JdbcTemplate jdbc;

    private EnergyDataController controller;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(USER_ID, "enterprise", "王矿长", "enterprise",
                ORG_ID, "贵州黔能矿业", "ROLE_ENTERPRISE", "SELF");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        controller = new EnergyDataController(mapper, jdbc);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void saveRejectsMissingProduct() {
        Result<Map<String, Object>> result = controller.save(row(null));
        assertEquals(400, result.getCode());
        verify(mapper, never()).insert(any(EntActivityData.class));
    }

    @Test
    void saveRejectsForeignProduct() {
        when(jdbc.queryForObject(contains("FROM ent_product"), eq(Long.class), eq(PRODUCT_ID), eq(ORG_ID)))
                .thenReturn(0L);
        Result<Map<String, Object>> result = controller.save(row(PRODUCT_ID));
        assertEquals(400, result.getCode());
        verify(mapper, never()).insert(any(EntActivityData.class));
    }

    @Test
    void saveForcesOrgAndPersistsProduct() {
        when(jdbc.queryForObject(contains("FROM ent_product"), eq(Long.class), eq(PRODUCT_ID), eq(ORG_ID)))
                .thenReturn(1L);
        stubEffectiveFactor();
        Result<Map<String, Object>> result = controller.save(row(PRODUCT_ID));
        assertEquals(0, result.getCode());
        verify(mapper).insert(org.mockito.ArgumentMatchers.argThat(
                (EntActivityData data) -> data.getOrgId() == ORG_ID && data.getProductId() == PRODUCT_ID
                        && data.getFactorValue().compareTo(new BigDecimal("5703")) == 0
                        && "kgCO2e/万kWh".equals(data.getUnit())));
    }

    @Test
    void repeatedSaveUpdatesExistingRowInsteadOfInserting() {
        when(jdbc.queryForObject(contains("FROM ent_product"), eq(Long.class), eq(PRODUCT_ID), eq(ORG_ID)))
                .thenReturn(1L);
        stubEffectiveFactor();
        when(jdbc.queryForList(contains("FROM ent_activity_data"), eq(Long.class),
                eq(ORG_ID), eq("2026-10"), eq(PRODUCT_ID), eq("电力（外购）"), eq("2")))
                .thenReturn(java.util.List.of(9001L));
        EntActivityData existing = new EntActivityData();
        existing.setId(9001L);
        existing.setOrgId(ORG_ID);
        existing.setDataStatus("DRAFT");
        when(mapper.selectById(9001L)).thenReturn(existing);

        Result<Map<String, Object>> result = controller.save(row(PRODUCT_ID));

        assertEquals(0, result.getCode());
        assertEquals(9001L, result.getData().get("id"));
        verify(mapper).updateById(org.mockito.ArgumentMatchers.argThat(
                (EntActivityData data) -> data.getId() == 9001L && data.getOrgId() == ORG_ID));
        verify(mapper, never()).insert(any(EntActivityData.class));
    }

    @Test
    void saveIgnoresForgedClientFactorValue() {
        when(jdbc.queryForObject(contains("FROM ent_product"), eq(Long.class), eq(PRODUCT_ID), eq(ORG_ID)))
                .thenReturn(1L);
        stubEffectiveFactor();
        EntActivityData forged = row(PRODUCT_ID);
        forged.setFactorValue(new BigDecimal("1"));

        Result<Map<String, Object>> result = controller.save(forged);

        assertEquals(0, result.getCode());
        verify(mapper).insert(org.mockito.ArgumentMatchers.argThat(
                (EntActivityData data) -> data.getFactorValue().compareTo(new BigDecimal("5703")) == 0
                        && data.getEmissionCo2e().compareTo(new BigDecimal("570300.0000")) == 0));
    }

    @Test
    void saveRejectsUnavailableFactor() {
        when(jdbc.queryForObject(contains("FROM ent_product"), eq(Long.class), eq(PRODUCT_ID), eq(ORG_ID)))
                .thenReturn(1L);
        when(jdbc.queryForList(contains("FROM emission_factor"), eq(6001L), eq(ORG_ID)))
                .thenReturn(java.util.List.of());

        Result<Map<String, Object>> result = controller.save(row(PRODUCT_ID));

        assertEquals(400, result.getCode());
        verify(mapper, never()).insert(any(EntActivityData.class));
    }

    @Test
    void saveRejectsNegativeGwp() {
        EntActivityData row = row(PRODUCT_ID);
        row.setGwp(new BigDecimal("-1"));

        Result<Map<String, Object>> result = controller.save(row);

        assertEquals(400, result.getCode());
        verify(mapper, never()).insert(any(EntActivityData.class));
    }

    @Test
    void listRejectsPageSizeAbove100() {
        BizException error = org.junit.jupiter.api.Assertions.assertThrows(BizException.class,
                () -> controller.list(1, 1000, null));
        assertEquals(400, error.getCode());
        verify(mapper, never()).selectPage(any(), any());
    }

    @Test
    void listRejectsNonPositivePageSize() {
        BizException error = org.junit.jupiter.api.Assertions.assertThrows(BizException.class,
                () -> controller.list(1, 0, null));
        assertEquals(400, error.getCode());
        verify(mapper, never()).selectPage(any(), any());
    }

    private void stubEffectiveFactor() {
        when(jdbc.queryForList(contains("FROM emission_factor"), eq(6001L), eq(ORG_ID)))
                .thenReturn(java.util.List.of(Map.of(
                        "factorValue", new BigDecimal("5703"),
                        "unit", "kgCO2e/万kWh",
                        "scope", "2")));
    }

    private EntActivityData row(Long productId) {
        EntActivityData row = new EntActivityData();
        row.setPeriod("2026-10");
        row.setActivityName("电力（外购）");
        row.setQuantity(new BigDecimal("100"));
        row.setUnit("万kWh");
        row.setFactorId(6001L);
        row.setFactorValue(new BigDecimal("5703"));
        row.setScope("2");
        row.setProductId(productId);
        return row;
    }
}
