package com.qnct.controller.gov;

import com.qnct.common.BizException;
import com.qnct.common.PageQuery;
import com.qnct.common.Result;
import com.qnct.security.DataScopeContext;
import com.qnct.security.SecurityUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 省厅端 · 护照申请初审
 *   PENDING_GOV -> PENDING_AGENCY（通过，生成待领取核查任务）
 *   PENDING_GOV -> GOV_REJECTED（退回）
 */
@RestController
@RequestMapping("/api/v1/gov/passport")
public class GovPassportController {

    private static final String CHECKLIST_JSON = """
            ["⚠ 方法学与边界待核对","⚠ 活动数据与凭证待核对","⚠ 排放因子与计算待核对","⚠ CBAM/ISO 14067 一致性待核对"]
            """.trim();

    private final JdbcTemplate jdbc;

    public GovPassportController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/pending")
    public Result<List<Map<String, Object>>> pending(@RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer size) {
        String city = DataScopeContext.regionCity();
        String select = """
                SELECT pa.application_no AS applicationNo, o.name AS entName,
                       pa.product_name AS productName, pa.standard, pa.apply_type AS applyType,
                       pa.submit_time AS submitTime, pa.product_id AS productId,
                       pa.data_package_id AS dataPackageId
                """;
        String from = """
                FROM passport_application pa
                JOIN sys_org o ON o.id = pa.org_id AND o.deleted = 0
                WHERE pa.deleted = 0 AND pa.status = 'PENDING_GOV'
                """ + (city == null ? "" : " AND o.city = ? ") + """
                """;
        Object[] scopeArgs = city == null ? new Object[]{} : new Object[]{city};
        if (!PageQuery.requested(page, size)) {
            String sql = select + from + " ORDER BY pa.submit_time ASC, pa.id ASC LIMIT 100";
            return Result.ok(jdbc.queryForList(sql, scopeArgs));
        }
        PageQuery pq = PageQuery.of(page, size);
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + from, Long.class, scopeArgs);
        Object[] dataArgs = city == null
                ? new Object[]{pq.size(), pq.offset()}
                : new Object[]{city, pq.size(), pq.offset()};
        String sql = select + from + " ORDER BY pa.submit_time ASC, pa.id ASC LIMIT ? OFFSET ?";
        return Result.okPage(jdbc.queryForList(sql, dataArgs), total == null ? 0 : total);
    }

    @PostMapping("/{applicationNo}/decide")
    @Transactional(rollbackFor = Exception.class)
    public Result<Map<String, Object>> decide(@PathVariable String applicationNo,
                                              @RequestBody Map<String, String> body) {
        String decision = body.getOrDefault("decision", "PASS").trim().toUpperCase();
        if (!"PASS".equals(decision) && !"REJECT".equals(decision)) {
            throw new BizException(400, "decision 只能为 PASS 或 REJECT");
        }
        String comment = body.getOrDefault("comment", "").trim();
        String city = DataScopeContext.regionCity();
        String sql = """
                SELECT pa.id, pa.application_no, pa.org_id, pa.product_id, pa.product_name,
                       COALESCE(pa.standard, pa.apply_type) AS standard, pa.status,
                       pa.data_package_id
                FROM passport_application pa
                JOIN sys_org o ON o.id = pa.org_id AND o.deleted = 0
                WHERE pa.application_no = ? AND pa.deleted = 0
                """ + (city == null ? "" : " AND o.city = ? ") + """
                FOR UPDATE
                """;
        List<Map<String, Object>> rows = city == null
                ? jdbc.queryForList(sql, applicationNo)
                : jdbc.queryForList(sql, applicationNo, city);
        if (rows.isEmpty()) {
            throw new BizException(404, "护照申请不存在或无权操作");
        }
        Map<String, Object> row = rows.get(0);
        String current = String.valueOf(row.get("status"));
        if (!"PENDING_GOV".equals(current)) {
            throw new BizException(409, "当前状态 [" + current + "] 不可初审");
        }
        long applicationId = ((Number) row.get("id")).longValue();
        boolean pass = "PASS".equals(decision);
        String nextStatus = pass ? "PENDING_AGENCY" : "GOV_REJECTED";
        jdbc.update("""
                UPDATE passport_application
                SET status=?, gov_reviewer_id=?, gov_review_time=NOW(),
                    gov_review_comment=?, update_time=NOW()
                WHERE id=?
                """, nextStatus, SecurityUtils.userId(), comment, applicationId);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("applicationNo", applicationNo);
        out.put("decision", decision);
        out.put("status", nextStatus);
        if (pass) {
            String reviewNo = "AR-" + applicationNo;
            jdbc.update("""
                    INSERT INTO agency_review
                      (review_no, application_id, package_id, agency_id, standard, status, checklist_json)
                    SELECT ?, ?, ?, NULL, ?, 'PENDING', ?
                    FROM DUAL
                    WHERE NOT EXISTS (SELECT 1 FROM agency_review WHERE review_no = ?)
                    """, reviewNo, applicationId, row.get("data_package_id"),
                    row.get("standard"), CHECKLIST_JSON, reviewNo);
            out.put("reviewNo", reviewNo);
        }
        out.put("decidedAt", LocalDateTime.now().toString());
        return Result.ok(out);
    }
}
