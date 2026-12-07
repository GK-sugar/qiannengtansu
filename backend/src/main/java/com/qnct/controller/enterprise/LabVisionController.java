package com.qnct.controller.enterprise;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.config.RateLimit;
import com.qnct.security.SecurityUtils;
import com.qnct.service.McoalComplianceService;
import com.qnct.service.StorageGateway;
import com.qnct.service.VisionGateway;
import com.qnct.service.impl.McoalComplianceServiceImpl.ComplianceResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

/**
 * 企业端 · 化验单识别（API-2 多模态 qwen3-vl-plus，无 Key 演示降级）
 * 识别 → 人工复核 → 确认入库（lab_report + lab_report_item），
 * 并把低位发热量同步到当月原煤活动数据，打通「识别 → 填报 → 核算」闭环。
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/enterprise/lab-report")
public class LabVisionController {

    private final VisionGateway vision;
    private final StorageGateway storage;
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final McoalComplianceService coalService;

    public LabVisionController(VisionGateway vision, StorageGateway storage,
                               JdbcTemplate jdbc, ObjectMapper objectMapper,
                               McoalComplianceService coalService) {
        this.vision = vision;
        this.storage = storage;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.coalService = coalService;
    }

    /** 化验单照片(Base64 dataUrl) → 结构化字段（调用视觉模型真实读图，不可用时明确报错） */
    @PostMapping("/recognize")
    @RateLimit(requests = 5, seconds = 60, key = "lab:recognize")
    public Result<Map<String, Object>> recognize(@RequestBody Map<String, String> body) {
        String image = body.getOrDefault("image", "");
        if (image.length() > 8 * 1024 * 1024) throw new BizException(400, "图片过大（base64 ≤ 8MB）");
        Map<String, Object> fields = vision.extractLabFields(image);
        if (image != null && !image.isBlank()) {
            fields.put("filePath", storage.saveBase64("lab", image));
        }
        return Result.ok(fields);
    }

    @PostMapping("/confirm")
    @Transactional
    public Result<Map<String, Object>> confirm(@RequestBody Map<String, Object> body) {
        Long orgId = SecurityUtils.orgId();
        Long operatorId = SecurityUtils.userId();
        @SuppressWarnings("unchecked")
        Map<String, Object> fields = body.get("fields") instanceof Map<?, ?> m
                ? (Map<String, Object>) m : body;
        BigDecimal confidence = num(fields.get("confidence"));
        if (confidence != null && (confidence.compareTo(BigDecimal.ZERO) < 0
                || confidence.compareTo(BigDecimal.ONE) > 0)) {
            confidence = null;
        }
        final BigDecimal finalConfidence = confidence;

        String reportNo = str(fields.get("reportNo") != null ? fields.get("reportNo") : body.get("reportNo"),
                "HN-" + System.currentTimeMillis() % 100000);
        String coalType = str(fields.get("coalType"), "原煤");
        String labName = str(fields.get("labName"), "贵州省煤质检测中心");
        String sampleDate = str(fields.get("sampleDate"), LocalDate.now().toString());
        BigDecimal ncv = num(fields.get("ncv"));

        // 同一企业同一化验单号只允许确认一次；重复确认直接回显已有结果，不再新增报告/明细
        List<Map<String, Object>> existing = jdbc.queryForList(
                "SELECT id FROM lab_report WHERE org_id=? AND report_no=? AND deleted=0 "
                        + "ORDER BY id DESC LIMIT 1 FOR UPDATE", orgId, reportNo);
        if (!existing.isEmpty()) {
            long existingId = ((Number) existing.get(0).get("id")).longValue();
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("confirmed", true);
            out.put("already", true);
            out.put("reportId", existingId);
            out.put("reportNo", reportNo);
            out.put("labNo", reportNo);
            out.put("ncv", ncv);
            out.put("syncedToActivity", false);
            out.put("period", LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM")));
            out.put("compliance", compliancePayload(existingId));
            out.put("toCalc", "该化验单已确认入库，未重复写入");
            return Result.ok(out);
        }

        String reportJson;
        try {
            reportJson = objectMapper.writeValueAsString(fields);
        } catch (Exception e) {
            reportJson = "{}";
        }

        KeyHolder kh = new GeneratedKeyHolder();
        final String finalReportNo = reportNo;
        final String finalCoalType = coalType;
        final String finalLabName = labName;
        final String finalSampleDate = sampleDate;
        final String finalJson = reportJson;
        final Long finalOrgId = orgId;
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO lab_report (org_id, report_no, report_name, sample_type, sample_date, test_date, lab_name, ocr_engine, ocr_result_json, ocr_confidence, parse_status, confirm_by, confirm_time, create_time, update_time, deleted) "
                            + "VALUES (?,?,?,?,?,?,?,?,?,?, 'CONFIRMED', ?, NOW(), NOW(), NOW(), 0)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, finalOrgId);
            ps.setString(2, finalReportNo);
            ps.setString(3, finalCoalType + "化验单");
            ps.setString(4, finalCoalType);
            ps.setString(5, finalSampleDate);
            ps.setString(6, LocalDate.now().toString());
            ps.setString(7, finalLabName);
            ps.setString(8, "QWEN-VL");
            ps.setString(9, finalJson);
            ps.setBigDecimal(10, finalConfidence);
            ps.setLong(11, operatorId);
            return ps;
        }, kh);
        Number key = kh.getKey();
        long reportId = key == null ? 0L : key.longValue();

        // 明细字段入库
        List<Object[]> items = new LinkedList<>();
        addItem(items, reportId, "低位发热量", ncv, "GJ/t", confidence);
        addItem(items, reportId, "灰分", num(fields.get("ash")), "%", confidence);
        addItem(items, reportId, "硫分", num(fields.get("sulfur")), "%", confidence);
        addItem(items, reportId, "水分", num(fields.get("moisture")), "%", confidence);
        for (Object[] it : items) {
            jdbc.update("INSERT INTO lab_report_item (report_id,item_name,item_value,unit,confidence,manual_fixed,create_time) VALUES (?,?,?,?,?,0,NOW())",
                    it[0], it[1], it[2], it[3], it[4]);
        }

        // 低位发热量同步到当月原煤活动数据
        BigDecimal factorValue = null;
        if (ncv != null && ncv.compareTo(BigDecimal.ZERO) > 0) {
            // kgCO2e/t = NCV(GJ/t) × 26.37(tC/TJ)/1000 × 44/12 × 0.93
            factorValue = ncv.multiply(new BigDecimal("26.37"))
                    .multiply(new BigDecimal("44")).divide(new BigDecimal("12"), 6, RoundingMode.HALF_UP)
                    .multiply(new BigDecimal("0.93")).setScale(4, RoundingMode.HALF_UP);
        }
        String period = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));
        int synced = 0;
        if (factorValue != null) {
            List<Map<String, Object>> exists = jdbc.queryForList(
                    "SELECT id, quantity FROM ent_activity_data WHERE org_id=? AND period=? AND activity_name LIKE '原煤%' AND deleted=0 ORDER BY id DESC LIMIT 1",
                    orgId, period);
            if (!exists.isEmpty()) {
                Map<String, Object> row = exists.get(0);
                long id = ((Number) row.get("id")).longValue();
                BigDecimal qty = row.get("quantity") == null ? BigDecimal.ZERO : new BigDecimal(row.get("quantity").toString());
                jdbc.update("UPDATE ent_activity_data SET factor_value=?, emission_co2e=?, update_time=NOW() WHERE id=?",
                        factorValue, qty.multiply(factorValue), id);
            } else {
                jdbc.update("INSERT INTO ent_activity_data (org_id,period_type,period,activity_type,activity_name,quantity,unit,factor_value,emission_co2e,scope,data_status,create_time,deleted) "
                                + "VALUES (?,?,?,?,?,?,?,?,?, '1','DRAFT',NOW(),0)",
                        orgId, "MONTH", period, "ENERGY", "原煤（燃烧）", BigDecimal.ZERO, "t", factorValue, BigDecimal.ZERO);
            }
            synced = 1;
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("confirmed", true);
        out.put("reportId", reportId);
        out.put("reportNo", reportNo);
        out.put("labNo", reportNo);
        out.put("ncv", ncv);
        out.put("coalFactor", factorValue);
        out.put("syncedToActivity", synced == 1);
        out.put("period", period);
        // FR-09 煤质合规校验（异常忽略，不回滚主事务）
        out.put("compliance", compliancePayload(reportId));
        out.put("toCalc", "化验单已入库，低位发热量已同步当月原煤活动数据");
        return Result.ok(out);
    }

    /** FR-09 合规结果转响应；校验异常降级为空，不影响化验单主流程。 */
    private Map<String, Object> compliancePayload(long reportId) {
        if (reportId <= 0) {
            return null;
        }
        try {
            ComplianceResult compliance = coalService.check(reportId);
            return compliance == null ? null : Map.of(
                    "status", compliance.status,
                    "thresholds", compliance.thresholds,
                    "actuals", compliance.actuals,
                    "deviations", compliance.deviations,
                    "passMap", compliance.passMap);
        } catch (Exception ex) {
            log.warn("煤质合规校验异常（已忽略，不影响化验单入库）：reportId={}, err={}", reportId, ex.getMessage());
            return null;
        }
    }

    /** FR-09 煤质合规校验（单独查询；仅限本企业化验单） */
    @GetMapping("/{id}/coal-check")
    public Result<Map<String, Object>> coalCheck(@PathVariable Long id) {
        Long orgId = SecurityUtils.orgId();
        List<Long> owners = jdbc.queryForList(
                "SELECT org_id FROM lab_report WHERE id=? AND deleted=0", Long.class, id);
        if (owners.isEmpty()) {
            return Result.fail(404, "化验单不存在");
        }
        if (!orgId.equals(owners.get(0))) {
            return Result.fail(403, "无权查看其他企业的化验单");
        }
        ComplianceResult r = coalService.check(id);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("reportId", id);
        out.put("status", r.status);
        out.put("thresholds", r.thresholds);
        out.put("actuals", r.actuals);
        out.put("deviations", r.deviations);
        out.put("rules", r.rules);
        out.put("passMap", r.passMap);
        return Result.ok(out);
    }

    private void addItem(List<Object[]> items, long reportId, String name, BigDecimal value, String unit,
                         BigDecimal confidence) {
        if (value != null) {
            items.add(new Object[]{reportId, name, value, unit, confidence});
        }
    }

    private String str(Object v, String def) {
        return v == null || v.toString().isBlank() ? def : v.toString();
    }

    private BigDecimal num(Object v) {
        if (v == null) {
            return null;
        }
        try {
            return new BigDecimal(v.toString().trim());
        } catch (Exception e) {
            return null;
        }
    }
}
