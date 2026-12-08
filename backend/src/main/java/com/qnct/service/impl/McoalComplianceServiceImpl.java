package com.qnct.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.qnct.entity.GovAnomalyAlert;
import com.qnct.entity.SysDictItem;
import com.qnct.mapper.GovAnomalyAlertMapper;
import com.qnct.mapper.SysDictItemMapper;
import com.qnct.service.McoalComplianceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * FR-09 煤质合规校验
 * 校验依据：
 *   NCV（低位发热量）≥ COAL_NCV_MIN  (默认 18 MJ/kg，GJ/t 时 = 18)
 *   灰分 Ash ≤ COAL_ASH_MAX          (默认 35%)
 *   硫分 Sulfur ≤ COAL_SULFUR_MAX    (默认 3%)
 *   水分 Moisture ≤ COAL_MOISTURE_MAX (默认 15%)
 * 阈值优先从 sys_dict_item 读取 dict_code=COAL_QUALITY_THRESHOLD，item_value 存数值。
 * 校验不通过时写 gov_anomaly_alert（data_type='COAL_QUALITY', rule_code='FR-09'）。
 */
@Service
public class McoalComplianceServiceImpl implements McoalComplianceService {

    private static final Logger log = LoggerFactory.getLogger(McoalComplianceServiceImpl.class);

    /** 默认阈值（与《商品煤质量管理暂行办法》一致：灰分 ≤30%、硫分 ≤1.0%；水分无国标，按贸易惯例 15%） */
    private static final BigDecimal DEFAULT_NCV_MIN = new BigDecimal("18.0");
    private static final BigDecimal DEFAULT_ASH_MAX = new BigDecimal("30.0");
    private static final BigDecimal DEFAULT_SULFUR_MAX = new BigDecimal("1.0");
    private static final BigDecimal DEFAULT_MOISTURE_MAX = new BigDecimal("15.0");

    private final JdbcTemplate jdbc;
    private final SysDictItemMapper dictItemMapper;
    private final GovAnomalyAlertMapper alertMapper;

    public McoalComplianceServiceImpl(JdbcTemplate jdbc,
                                      SysDictItemMapper dictItemMapper,
                                      GovAnomalyAlertMapper alertMapper) {
        this.jdbc = jdbc;
        this.dictItemMapper = dictItemMapper;
        this.alertMapper = alertMapper;
    }

    /** 校验结果 VO */
    public static class ComplianceResult {
        public String status;           // PASS / FAIL
        public Map<String, BigDecimal> thresholds = new LinkedHashMap<>();
        public Map<String, BigDecimal> actuals = new LinkedHashMap<>();
        public Map<String, String> deviations = new LinkedHashMap<>();
        public Map<String, String> rules = new LinkedHashMap<>();
        public Map<String, Boolean> passMap = new LinkedHashMap<>();
        public List<Map<String, Object>> alertsSaved;

        public boolean isPass() { return "PASS".equals(status); }
    }

    @Override
    public ComplianceResult check(Long labReportId) {
        ComplianceResult result = new ComplianceResult();

        // 1) 读阈值
        BigDecimal ncvMin = dictNumber("COAL_NCV_MIN", DEFAULT_NCV_MIN);
        BigDecimal ashMax = dictNumber("COAL_ASH_MAX", DEFAULT_ASH_MAX);
        BigDecimal sulfurMax = dictNumber("COAL_SULFUR_MAX", DEFAULT_SULFUR_MAX);
        BigDecimal moistureMax = dictNumber("COAL_MOISTURE_MAX", DEFAULT_MOISTURE_MAX);

        result.thresholds.put("ncv_min", ncvMin);
        result.thresholds.put("ash_max", ashMax);
        result.thresholds.put("sulfur_max", sulfurMax);
        result.thresholds.put("moisture_max", moistureMax);

        result.rules.put("ncv", "低位发热量 ≥ " + ncvMin + " GJ/t");
        result.rules.put("ash", "灰分 ≤ " + ashMax + " %");
        result.rules.put("sulfur", "硫分 ≤ " + sulfurMax + " %");
        result.rules.put("moisture", "水分 ≤ " + moistureMax + " %");

        // 2) 查 lab_report_item
        Map<String, BigDecimal> itemMap = new LinkedHashMap<>();
        try {
            List<Map<String, Object>> items = jdbc.queryForList(
                    "SELECT item_name, item_value FROM lab_report_item WHERE report_id=?",
                    labReportId);
            for (Map<String, Object> row : items) {
                String name = (String) row.get("item_name");
                BigDecimal val = row.get("item_value") == null ? null : new BigDecimal(row.get("item_value").toString());
                if (name == null || val == null) continue;
                if (name.contains("低位发热量")) itemMap.put("ncv", val);
                else if (name.contains("灰分")) itemMap.put("ash", val);
                else if (name.contains("硫分") || name.contains("全硫")) itemMap.put("sulfur", val);
                else if (name.contains("水分")) itemMap.put("moisture", val);
            }
        } catch (Exception e) {
            // 子表可能无数据；查询失败需留痕，但不阻断主流程
            log.warn("煤质校验：读取化验明细失败，reportId={}", labReportId, e);
        }

        // 3) 没有明细时，尝试解析 ocr_result_json
        if (itemMap.isEmpty()) {
            try {
                List<Map<String, Object>> rows = jdbc.queryForList(
                        "SELECT org_id, ocr_result_json, report_no FROM lab_report WHERE id=?",
                        labReportId);
                if (!rows.isEmpty()) {
                    String json = rows.get(0).get("ocr_result_json") == null ? "" : rows.get(0).get("ocr_result_json").toString();
                    // 简单字符串提取
                    extractFromJson(json, itemMap);
                }
            } catch (Exception e) {
                log.warn("煤质校验：读取 OCR 结果失败，reportId={}", labReportId, e);
            }
        }

        BigDecimal ncv = itemMap.get("ncv");
        BigDecimal ash = itemMap.get("ash");
        BigDecimal sulfur = itemMap.get("sulfur");
        BigDecimal moisture = itemMap.get("moisture");

        result.actuals.put("ncv", ncv);
        result.actuals.put("ash", ash);
        result.actuals.put("sulfur", sulfur);
        result.actuals.put("moisture", moisture);

        // 4) 逐项比对
        boolean allPass = true;
        allPass &= checkOne(result, "ncv", ncv, ">=", ncvMin);
        allPass &= checkOne(result, "ash", ash, "<=", ashMax);
        allPass &= checkOne(result, "sulfur", sulfur, "<=", sulfurMax);
        allPass &= checkOne(result, "moisture", moisture, "<=", moistureMax);
        result.status = allPass ? "PASS" : "FAIL";

        // 5) FAIL 写 gov_anomaly_alert
        if (!allPass) {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT org_id, report_no FROM lab_report WHERE id=?", labReportId);
            if (!rows.isEmpty()) {
                Long orgId = ((Number) rows.get(0).get("org_id")).longValue();
                String reportNo = (String) rows.get(0).get("report_no");
                GovAnomalyAlert alert = new GovAnomalyAlert();
                alert.setAlertNo(generateAlertNo(labReportId));
                alert.setOrgId(orgId);
                alert.setDataType("COAL_QUALITY");
                alert.setDataId(labReportId);
                alert.setRuleCode("FR-09");
                alert.setAlertLevel("MEDIUM");
                alert.setAlertDesc("煤质合规校验未通过：" + result.deviations.values());
                alert.setCompareDesc("报告号 " + reportNo);
                alert.setStatus("PENDING");
                alert.setCreateTime(LocalDateTime.now());
                try {
                    alertMapper.insert(alert);
                } catch (Exception e) {
                    // 预警未落库属于合规链路故障，必须进错误日志
                    log.error("煤质校验：FR-09 异常预警写入失败，reportId={} orgId={}", labReportId, orgId, e);
                }
            }
        }

        return result;
    }

    private boolean checkOne(ComplianceResult r, String key, BigDecimal actual, String op, BigDecimal threshold) {
        if (actual == null) {
            r.deviations.put(key, "缺失（未检测）");
            r.passMap.put(key, false);
            return false;
        }
        boolean pass;
        String dev;
        if (">=".equals(op)) {
            pass = actual.compareTo(threshold) >= 0;
            dev = pass ? "达标（" + actual + " ≥ " + threshold + "）"
                    : "不足（" + actual + " < " + threshold + "，差 " + threshold.subtract(actual).setScale(3, RoundingMode.HALF_UP) + "）";
        } else {
            pass = actual.compareTo(threshold) <= 0;
            dev = pass ? "达标（" + actual + " ≤ " + threshold + "）"
                    : "超标（" + actual + " > " + threshold + "，超 " + actual.subtract(threshold).setScale(3, RoundingMode.HALF_UP) + "）";
        }
        r.deviations.put(key, dev);
        r.passMap.put(key, pass);
        return pass;
    }

    /** 预警编号：YJ-日期-化验单id-8位随机；前缀与种子数据 YJ-2026-xxxx 保持一致。 */
    static String generateAlertNo(Long labReportId) {
        return "YJ-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                + "-" + labReportId
                + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private BigDecimal dictNumber(String code, BigDecimal def) {
        try {
            List<SysDictItem> items = dictItemMapper.selectList(new LambdaQueryWrapper<SysDictItem>()
                    .eq(SysDictItem::getDictCode, code)
                    .eq(SysDictItem::getEnabled, 1));
            if (!items.isEmpty() && items.get(0).getItemValue() != null) {
                return new BigDecimal(items.get(0).getItemValue().trim());
            }
        } catch (Exception e) {
            log.warn("煤质校验：读取阈值字典失败，code={}，使用默认值 {}", code, def, e);
        }
        return def;
    }

    private void extractFromJson(String json, Map<String, BigDecimal> out) {
        if (json == null || json.isBlank()) return;
        try {
            if (json.contains("\"ncv\"")) {
                String val = extractNum(json, "\"ncv\"");
                if (val != null) out.put("ncv", new BigDecimal(val));
            }
            if (json.contains("\"ash\"")) {
                String val = extractNum(json, "\"ash\"");
                if (val != null) out.put("ash", new BigDecimal(val));
            }
            if (json.contains("\"sulfur\"")) {
                String val = extractNum(json, "\"sulfur\"");
                if (val != null) out.put("sulfur", new BigDecimal(val));
            }
            if (json.contains("\"moisture\"")) {
                String val = extractNum(json, "\"moisture\"");
                if (val != null) out.put("moisture", new BigDecimal(val));
            }
        } catch (Exception e) {
            log.warn("煤质校验：OCR JSON 解析失败，将忽略明细", e);
        }
    }

    private String extractNum(String json, String key) {
        int i = json.indexOf(key);
        if (i < 0) return null;
        int colon = json.indexOf(':', i);
        if (colon < 0) return null;
        int j = colon + 1;
        while (j < json.length() && Character.isWhitespace(json.charAt(j))) j++;
        if (j >= json.length()) return null;
        int start = j;
        if (json.charAt(j) == '"') {
            j++;
            start = j;
            while (j < json.length() && json.charAt(j) != '"') j++;
        } else {
            while (j < json.length() && (Character.isDigit(json.charAt(j)) || json.charAt(j) == '.' || json.charAt(j) == '-' || json.charAt(j) == 'e' || json.charAt(j) == 'E')) j++;
        }
        String num = json.substring(start, j).trim();
        try {
            new BigDecimal(num);
            return num;
        } catch (Exception e) {
            return null;
        }
    }
}
