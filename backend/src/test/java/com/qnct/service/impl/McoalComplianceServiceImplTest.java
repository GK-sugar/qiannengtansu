package com.qnct.service.impl;

import com.qnct.entity.GovAnomalyAlert;
import com.qnct.mapper.GovAnomalyAlertMapper;
import com.qnct.mapper.SysDictItemMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * issue #91：煤质校验不合格写预警时必须生成 alert_no，避免 NOT NULL 列缺省导致静默丢失。
 */
class McoalComplianceServiceImplTest {

    private static final long REPORT_ID = 4026L;
    private static final long ORG_ID = 1001L;

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final SysDictItemMapper dictItemMapper = mock(SysDictItemMapper.class);
    private final GovAnomalyAlertMapper alertMapper = mock(GovAnomalyAlertMapper.class);
    private final McoalComplianceServiceImpl service =
            new McoalComplianceServiceImpl(jdbc, dictItemMapper, alertMapper);

    @Test
    void failingCoalQualityWritesAlertWithReportIdNumber() {
        stubCoalItems(Map.of("item_name", "全硫", "item_value", new BigDecimal("2.0")));
        stubReportRow();
        when(alertMapper.insert(any(GovAnomalyAlert.class))).thenReturn(1);

        service.check(REPORT_ID);

        org.mockito.ArgumentCaptor<GovAnomalyAlert> captor =
                org.mockito.ArgumentCaptor.forClass(GovAnomalyAlert.class);
        verify(alertMapper).insert(captor.capture());
        GovAnomalyAlert alert = captor.getValue();
        assertNotNull(alert.getAlertNo(), "alert_no 不能为空，否则 MySQL 严格模式会拒绝插入");
        assertTrue(alert.getAlertNo().matches("^YJ-\\d{8}-" + REPORT_ID + "-[0-9a-f]{8}$"),
                "编号应带化验单 id，实际：" + alert.getAlertNo());
        assertEquals(ORG_ID, alert.getOrgId());
        assertEquals(REPORT_ID, alert.getDataId());
        assertEquals("COAL_QUALITY", alert.getDataType());
        assertEquals("FR-09", alert.getRuleCode());
        assertEquals("PENDING", alert.getStatus());
    }

    @Test
    void alertNumbersStayUniqueAcrossChecks() {
        stubCoalItems(Map.of("item_name", "硫分", "item_value", new BigDecimal("2.0")));
        stubReportRow();
        when(alertMapper.insert(any(GovAnomalyAlert.class))).thenReturn(1);

        service.check(REPORT_ID);
        service.check(REPORT_ID);

        org.mockito.ArgumentCaptor<GovAnomalyAlert> captor =
                org.mockito.ArgumentCaptor.forClass(GovAnomalyAlert.class);
        verify(alertMapper, times(2)).insert(captor.capture());
        List<GovAnomalyAlert> alerts = captor.getAllValues();
        assertEquals(2, alerts.size());
        assertNotEquals(alerts.get(0).getAlertNo(), alerts.get(1).getAlertNo(),
                "相同化验单重复校验也不能撞 uk_alert_no");
    }

    @Test
    void passingCoalQualityDoesNotWriteAlert() {
        when(dictItemMapper.selectList(any())).thenReturn(List.of());
        when(jdbc.queryForList(contains("FROM lab_report_item"), eq(REPORT_ID)))
                .thenReturn(List.of(
                        Map.of("item_name", "低位发热量", "item_value", new BigDecimal("22.4")),
                        Map.of("item_name", "灰分", "item_value", new BigDecimal("20.0")),
                        Map.of("item_name", "硫分", "item_value", new BigDecimal("0.5")),
                        Map.of("item_name", "水分", "item_value", new BigDecimal("9.5"))));

        McoalComplianceServiceImpl.ComplianceResult result = service.check(REPORT_ID);

        assertEquals("PASS", result.status);
        verify(alertMapper, never()).insert(any(GovAnomalyAlert.class));
    }

    private void stubCoalItems(Map<String, Object>... items) {
        when(dictItemMapper.selectList(any())).thenReturn(List.of());
        when(jdbc.queryForList(contains("FROM lab_report_item"), eq(REPORT_ID)))
                .thenReturn(List.of(items));
    }

    private void stubReportRow() {
        when(jdbc.queryForList(contains("FROM lab_report WHERE id=?"), eq(REPORT_ID)))
                .thenReturn(List.of(Map.of("org_id", ORG_ID, "report_no", "BH-20261120-018")));
    }
}
