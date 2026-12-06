package com.qnct.controller.agency;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.config.RateLimit;
import com.qnct.security.SecurityUtils;
import com.qnct.service.LlmGateway;
import com.qnct.util.CarbonUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/agency/review")
public class AgencyReviewController {

    private static final Logger log = LoggerFactory.getLogger(AgencyReviewController.class);

    private final LlmGateway llm;
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public AgencyReviewController(LlmGateway llm, JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.llm = llm;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/tasks")
    public Result<List<Map<String, Object>>> tasks() {
        return Result.ok(jdbc.query("""
                SELECT ar.review_no, ar.standard, ar.checklist_json, ar.status,
                       ar.conclusion, ar.review_comment, o.name AS org_name,
                       pa.application_no, ar.agency_id
                FROM agency_review ar
                JOIN passport_application pa ON pa.id = ar.application_id AND pa.deleted = 0
                JOIN sys_org o ON o.id = pa.org_id AND o.deleted = 0
                WHERE (ar.agency_id IS NULL OR ar.agency_id = ?)
                ORDER BY ar.create_time DESC
                """, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("no", rs.getString("review_no"));
            row.put("org", rs.getString("org_name"));
            row.put("standard", rs.getString("standard"));
            row.put("checks", readJson(rs.getString("checklist_json")));
            row.put("status", rs.getString("status"));
            row.put("conclusion", rs.getString("conclusion"));
            row.put("comment", rs.getString("review_comment"));
            row.put("applicationNo", rs.getString("application_no"));
            row.put("assigned", rs.getObject("agency_id") != null);
            return row;
        }, SecurityUtils.orgId()));
    }

    @PostMapping("/polish")
    @RateLimit(requests = 6, seconds = 60, key = "agency:polish")
    public Result<Map<String, Object>> polish(@RequestBody Map<String, String> body) {
        String draft = body.getOrDefault("draft", "");
        if (draft.length() > 2000) throw new BizException(400, "复核意见最多 2000 字");
        String opinion = llm.chat("润色复核意见（专业、简短）：" + draft, null, null);
        return Result.ok(Map.of("opinion", opinion));
    }

    /**
     * 提交复核结论：写 agency_review 结论并推进护照申请状态。
     * 通过：PENDING_NATIONAL，并幂等生成 nat_final_issue PENDING；
     * 退回：AGENCY_REJECTED。
     */
    @PostMapping("/{no}/decide")
    @Transactional
    public Result<Map<String, Object>> decide(@PathVariable String no, @RequestBody Map<String, String> body) {
        String decision = body.getOrDefault("decision", "PASS");
        if (!"PASS".equals(decision) && !"REJECT".equals(decision)) {
            throw new BizException(400, "decision 只能为 PASS 或 REJECT");
        }
        String comment = body.getOrDefault("comment", "");
        Long agencyId = SecurityUtils.orgId();
        Long reviewerId = SecurityUtils.userId();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT ar.id, ar.application_id, ar.status, ar.agency_id, "
                        + "pa.application_no, pa.org_id, pa.product_id, pa.product_name, "
                        + "pa.status AS application_status, COALESCE(pa.standard, pa.apply_type) AS standard "
                        + "FROM agency_review ar "
                        + "JOIN passport_application pa ON pa.id=ar.application_id AND pa.deleted=0 "
                        + "WHERE ar.review_no=? AND (ar.agency_id IS NULL OR ar.agency_id=?) "
                        + "FOR UPDATE",
                no, agencyId);
        if (rows.isEmpty()) {
            throw new BizException(404, "复核任务不存在或不属于当前核查机构");
        }
        Map<String, Object> row = rows.get(0);
        if ("DONE".equals(row.get("status"))) {
            throw new BizException(409, "该复核已完成，不能重复提交");
        }
        String applicationStatus = String.valueOf(row.get("application_status"));
        if (!"PENDING_AGENCY".equals(applicationStatus)) {
            throw new BizException(409, "当前申请状态 [" + applicationStatus + "] 不可复核");
        }
        long reviewId = ((Number) row.get("id")).longValue();
        long applicationId = ((Number) row.get("application_id")).longValue();
        long orgId = ((Number) row.get("org_id")).longValue();
        boolean pass = "PASS".equals(decision);

        String period = null;
        BigDecimal totalT = null;
        BigDecimal intensityT = null;
        if (pass) {
            Object productIdValue = row.get("product_id");
            if (productIdValue == null) {
                throw new BizException(409, "申请未绑定产品，无法进入国家终审");
            }
            long productId = ((Number) productIdValue).longValue();
            List<Map<String, Object>> reports = jdbc.queryForList(
                    "SELECT id, period, total_co2e, intensity FROM carbon_report "
                            + "WHERE org_id=? AND product_id=? AND status='PUBLISHED' AND deleted=0 "
                            + "ORDER BY period DESC, id DESC LIMIT 1",
                    orgId, productId);
            if (reports.isEmpty()) {
                throw new BizException(409, "缺少已归档核算报告，无法进入国家终审");
            }
            Map<String, Object> report = reports.get(0);
            if (report.get("total_co2e") == null || report.get("intensity") == null) {
                throw new BizException(409, "核算报告缺少总量或强度，无法进入国家终审");
            }
            totalT = CarbonUnit.kgToT(new BigDecimal(report.get("total_co2e").toString()));
            intensityT = CarbonUnit.kgToT(new BigDecimal(report.get("intensity").toString()));
            period = report.get("period") == null ? null : String.valueOf(report.get("period"));
        }

        // 未分配任务先认领；已分配任务只更新复核人
        jdbc.update("UPDATE agency_review SET agency_id=? WHERE id=? AND agency_id IS NULL", agencyId, reviewId);
        jdbc.update("UPDATE passport_application SET agency_id=?, agency_reviewer_id=? WHERE id=?",
                agencyId, reviewerId, applicationId);

        boolean natIssueCreated = false;
        if (pass) {
            int inserted = jdbc.update("""
                    INSERT INTO nat_final_issue
                      (application_no, org_id, ent_name, period, product_name, agency_conclusion,
                       status, total_co2e, intensity, create_time, update_time)
                    SELECT pa.application_no, pa.org_id, o.name, ?, COALESCE(pa.product_name, p.product_name),
                           'PASSED', 'PENDING', ?, ?, NOW(), NOW()
                    FROM passport_application pa
                    JOIN sys_org o ON o.id = pa.org_id
                    LEFT JOIN ent_product p ON p.id = pa.product_id
                    WHERE pa.id = ?
                      AND NOT EXISTS (SELECT 1 FROM nat_final_issue n WHERE n.application_no = pa.application_no)
                    """, period, totalT, intensityT, applicationId);
            natIssueCreated = inserted > 0;
        }

        jdbc.update("UPDATE agency_review SET status='DONE', conclusion=?, review_comment=?, "
                        + "reviewer_id=?, review_time=NOW(), update_time=NOW() WHERE id=?",
                pass ? "PASS" : "FAIL", comment, reviewerId, reviewId);
        String nextStatus = pass ? "PENDING_NATIONAL" : "AGENCY_REJECTED";
        jdbc.update("UPDATE passport_application SET status=?, update_time=NOW() WHERE id=?",
                nextStatus, applicationId);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("no", no);
        out.put("decision", pass ? "PASS" : "REJECT");
        out.put("status", "DONE");
        out.put("applicationStatus", nextStatus);
        out.put("natIssueCreated", natIssueCreated);
        out.put("decidedAt", java.time.LocalDateTime.now().toString());
        return Result.ok(out);
    }

    private Object readJson(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, Object.class);
        } catch (Exception e) {
            log.error("复核清单 JSON 解析失败，jsonLength={}", json.length(), e);
            throw new BizException(500, "复核清单数据格式不正确，请联系管理员");
        }
    }
}
