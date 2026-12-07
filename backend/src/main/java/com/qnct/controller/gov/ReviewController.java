package com.qnct.controller.gov;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.common.BizException;
import com.qnct.common.PageQuery;
import com.qnct.common.Result;
import com.qnct.config.RateLimit;
import com.qnct.security.DataScopeContext;
import com.qnct.security.SecurityUtils;
import com.qnct.service.LlmGateway;
import com.qnct.service.ReviewScoringService;
import com.qnct.service.RuleEngineService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 省厅端 · 智能数据初审台（F6 波动比对 + LLM 生成预警原因）
 */
@RestController
@RequestMapping("/api/v1/gov/review")
public class ReviewController {

    private final LlmGateway llm;
    private final JdbcTemplate jdbc;
    private final ReviewScoringService scoring;
    private final ObjectMapper objectMapper;

    public ReviewController(LlmGateway llm, JdbcTemplate jdbc,
                            ReviewScoringService scoring, ObjectMapper objectMapper) {
        this.llm = llm;
        this.jdbc = jdbc;
        this.scoring = scoring;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/tasks")
    public Result<List<Map<String, Object>>> tasks(@RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer size,
                                                   @RequestParam(required = false) String city,
                                                   @RequestParam(required = false) String filter,
                                                   @RequestParam(required = false) String kw) {
        String scopeCity = DataScopeContext.regionCity();
        String effectiveCity = scopeCity != null ? scopeCity : (city == null || city.isBlank() ? null : city.trim());
        String select = """
                SELECT t.task_no AS no, o.name AS org, o.city,
                       CASE t.data_type
                           WHEN 'REPORT' THEN (SELECT r.period FROM carbon_report r WHERE r.id = t.source_biz_id)
                           WHEN 'PACKAGE' THEN (SELECT p.period FROM data_package p WHERE p.id = t.source_biz_id)
                           WHEN 'APPLICATION' THEN (SELECT p.period FROM passport_application a
                                                     JOIN data_package p ON p.id = a.data_package_id
                                                    WHERE a.id = t.source_biz_id)
                           ELSE NULL
                       END AS period,
                       NULL AS score,
                       t.status, t.data_type AS dataType, t.source_biz_id AS sourceBizId,
                       t.source_org_id AS sourceOrgId,
                       CASE t.data_type
                           WHEN 'REPORT' THEN (SELECT r.product_id FROM carbon_report r WHERE r.id = t.source_biz_id)
                           WHEN 'PACKAGE' THEN (SELECT p.product_id FROM data_package p WHERE p.id = t.source_biz_id)
                           WHEN 'APPLICATION' THEN (SELECT a.product_id FROM passport_application a WHERE a.id = t.source_biz_id)
                           ELSE NULL
                       END AS productId,
                       t.anomaly_count AS anomalyCount, t.rule_hits AS ruleHits,
                       (SELECT a.alert_desc FROM gov_anomaly_alert a
                        WHERE a.data_type = t.data_type AND a.data_id = t.source_biz_id
                        ORDER BY a.create_time DESC LIMIT 1) AS flag,
                       t.create_time AS createTime
                """;
        StringBuilder where = new StringBuilder("""
                 FROM gov_review_task t
                 LEFT JOIN sys_org o ON o.id = t.source_org_id AND o.deleted = 0
                 WHERE 1=1""");
        List<Object> args = new ArrayList<>();
        if (effectiveCity != null) {
            where.append(" AND o.city = ?");
            args.add(effectiveCity);
        }
        if (DataScopeContext.isSelfScope()) {
            Long uid = DataScopeContext.get().userId();
            if (uid == null) {
                where.append(" AND 1=0");
            } else {
                where.append(" AND t.reviewer_id = ?");
                args.add(uid);
            }
        }
        if ("flagged".equals(filter)) {
            where.append(" AND t.anomaly_count > 0");
        } else if ("passed".equals(filter)) {
            where.append(" AND t.status IN ('PASS','AUTO_PASS')");
        }
        String keyword = kw == null ? "" : kw.trim();
        if (!keyword.isEmpty()) {
            where.append(" AND (o.name LIKE ? OR t.task_no LIKE ?)");
            String like = "%" + keyword + "%";
            args.add(like);
            args.add(like);
        }
        String order = " ORDER BY t.create_time DESC, t.id DESC";
        if (!PageQuery.requested(page, size)) {
            String sql = select + where + order + " LIMIT 100";
            return Result.ok(attachScores(jdbc.queryForList(sql, args.toArray())));
        }
        PageQuery pq = PageQuery.of(page, size);
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + where, Long.class, args.toArray());
        List<Object> dataArgs = new ArrayList<>(args);
        dataArgs.add(pq.size());
        dataArgs.add(pq.offset());
        String sql = select + where + order + " LIMIT ? OFFSET ?";
        return Result.okPage(attachScores(jdbc.queryForList(sql, dataArgs.toArray())),
                total == null ? 0 : total);
    }

    /** 为列表行补上 F6 实时评分；无基准数据时 score 明确为 null，并给出原因。 */
    private List<Map<String, Object>> attachScores(List<Map<String, Object>> rows) {
        List<Map<String, Object>> out = new ArrayList<>(rows.size());
        Map<String, ReviewScoringService.Result> cache = new HashMap<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> item = new LinkedHashMap<>(row);
            Long orgId = asLong(item.get("sourceOrgId"));
            if (orgId == null) {
                item.put("score", null);
                out.add(item);
                continue;
            }
            Long productId = asLong(item.get("productId"));
            String period = item.get("period") == null ? null : String.valueOf(item.get("period"));
            ReviewScoringService.Result scored = cache.computeIfAbsent(
                    orgId + "|" + productId + "|" + period,
                    key -> scoring.score(orgId, productId, period));
            item.put("score", scored.score());
            if (scored.note() != null) {
                item.put("scoreNote", scored.note());
            }
            Object flag = item.get("flag");
            if ((flag == null || String.valueOf(flag).isBlank()) && !scored.anomalies().isEmpty()) {
                List<String> desc = new ArrayList<>();
                for (RuleEngineService.Anomaly anomaly : scored.anomalies()) {
                    desc.add(anomaly.getDesc());
                }
                item.put("flag", String.join("；", desc));
            }
            out.add(item);
        }
        return out;
    }

    /** LLM 生成预警原因（无 Key 降级知识库） */
    @PostMapping("/reason")
    @RateLimit(requests = 10, seconds = 60, key = "gov:reason")
    public Result<Map<String, Object>> reason(@RequestBody Map<String, String> body) {
        String desc = body.getOrDefault("desc", "");
        if (desc.length() > 2000) throw new BizException(400, "异常描述最多 2000 字");
        String answer = llm.chat("请用一段话解释本省企业数据异常的潜在原因与整改建议：" + desc, null, "省厅监管端");
        return Result.ok(Map.of("reason", answer, "live", llm.live()));
    }

    /** 初审通过：状态、审核人、时间、结论与 F6 结果同事务落库；重复提交幂等返回。 */
    @PostMapping("/{no}/pass")
    @Transactional(rollbackFor = Exception.class)
    public Result<Map<String, Object>> pass(@PathVariable String no,
                                            @RequestBody(required = false) Map<String, String> body) {
        return decide(no, true, body);
    }

    /** 初审退回：同 pass 落库审核信息，供后续整改/派单使用。 */
    @PostMapping("/{no}/reject")
    @Transactional(rollbackFor = Exception.class)
    public Result<Map<String, Object>> reject(@PathVariable String no,
                                              @RequestBody(required = false) Map<String, String> body) {
        return decide(no, false, body);
    }

    private Result<Map<String, Object>> decide(String no, boolean pass, Map<String, String> body) {
        if (no == null || no.isBlank()) {
            throw new BizException(400, "任务编号不能为空");
        }
        String comment = body == null || body.get("comment") == null ? "" : body.get("comment").trim();
        if (comment.length() > 2000) {
            throw new BizException(400, "审核意见最多 2000 字");
        }
        String effectiveComment = comment.isEmpty() ? (pass ? "初审通过" : "初审退回") : comment;
        String city = DataScopeContext.regionCity();
        String periodSql = """
                CASE t.data_type
                    WHEN 'REPORT' THEN (SELECT r.period FROM carbon_report r WHERE r.id = t.source_biz_id)
                    WHEN 'PACKAGE' THEN (SELECT p.period FROM data_package p WHERE p.id = t.source_biz_id)
                    WHEN 'APPLICATION' THEN (SELECT p.period FROM passport_application a
                                              JOIN data_package p ON p.id = a.data_package_id
                                             WHERE a.id = t.source_biz_id)
                    ELSE NULL
                END
                """;
        String productSql = """
                CASE t.data_type
                    WHEN 'REPORT' THEN (SELECT r.product_id FROM carbon_report r WHERE r.id = t.source_biz_id)
                    WHEN 'PACKAGE' THEN (SELECT p.product_id FROM data_package p WHERE p.id = t.source_biz_id)
                    WHEN 'APPLICATION' THEN (SELECT a.product_id FROM passport_application a WHERE a.id = t.source_biz_id)
                    ELSE NULL
                END
                """;
        String sql = "SELECT t.id, t.task_no, t.data_type AS dataType, t.source_org_id AS sourceOrgId, "
                + "t.status, t.reviewer_id AS reviewerId, " + periodSql + " AS period, "
                + productSql + " AS productId, o.city "
                + "FROM gov_review_task t JOIN sys_org o ON o.id = t.source_org_id AND o.deleted = 0 "
                + "WHERE t.task_no = ?" + (city == null ? "" : " AND o.city = ?") + " FOR UPDATE";
        List<Map<String, Object>> rows = city == null
                ? jdbc.queryForList(sql, no)
                : jdbc.queryForList(sql, no, city);
        if (rows.isEmpty()) {
            throw new BizException(404, "初审任务不存在或无权操作");
        }
        Map<String, Object> row = rows.get(0);
        if (DataScopeContext.isSelfScope()) {
            Long uid = DataScopeContext.get().userId();
            Object reviewer = row.get("reviewerId");
            if (uid == null || !(reviewer instanceof Number reviewerId) || reviewerId.longValue() != uid) {
                throw new BizException(403, "SELF 账号仅可审批本人经办的任务");
            }
        }
        String status = row.get("status") == null ? "" : String.valueOf(row.get("status"));
        String target = pass ? "PASS" : "REJECT";
        boolean already = pass
                ? ("PASS".equals(status) || "PASSED".equals(status))
                : "REJECT".equals(status);
        if (already) {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("no", no);
            out.put("status", target);
            out.put("comment", effectiveComment);
            out.put("already", true);
            return Result.ok(out);
        }
        if (!"PENDING".equals(status) && !"ALERT".equals(status)) {
            throw new BizException(409, "当前状态 [" + status + "] 不可" + (pass ? "通过" : "退回"));
        }
        Long orgId = asLong(row.get("sourceOrgId"));
        Long productId = asLong(row.get("productId"));
        String period = row.get("period") == null ? null : String.valueOf(row.get("period"));
        ReviewScoringService.Result scored = scoring.score(orgId, productId, period);
        String hitsJson = null;
        Integer anomalyCount = null;
        if (scored.note() == null) {
            anomalyCount = scored.anomalies().size();
            List<String> desc = new ArrayList<>();
            for (RuleEngineService.Anomaly anomaly : scored.anomalies()) {
                desc.add(anomaly.getDesc());
            }
            try {
                hitsJson = objectMapper.writeValueAsString(desc);
            } catch (JsonProcessingException e) {
                throw new BizException(500, "F6 规则结果序列化失败");
            }
        }
        int updated = jdbc.update("""
                UPDATE gov_review_task
                SET status=?, reviewer_id=?, review_comment=?, review_time=NOW(),
                    rule_hits=COALESCE(?, rule_hits), anomaly_count=COALESCE(?, anomaly_count),
                    update_time=NOW()
                WHERE id=? AND status IN ('PENDING','ALERT')
                """, target, SecurityUtils.userId(), effectiveComment, hitsJson, anomalyCount,
                ((Number) row.get("id")).longValue());
        if (updated == 0) {
            throw new BizException(409, "状态已变化，请刷新后重试");
        }
        if (pass) {
            // 初审通过自动生成待盖章意见书（幂等：同一任务只生成一份）
            Long taskId = ((Number) row.get("id")).longValue();
            String letterNo = "GL-" + java.time.Year.now().getValue() + "-" + String.format("%04d", taskId);
            jdbc.update("""
                    INSERT INTO gov_approval_letter (letter_no, application_id, review_task_id, org_id, content)
                    SELECT ?, CASE WHEN t.data_type='APPLICATION' THEN t.source_biz_id ELSE NULL END,
                           t.id, t.source_org_id, ?
                    FROM gov_review_task t
                    WHERE t.id=? AND NOT EXISTS
                      (SELECT 1 FROM gov_approval_letter l WHERE l.review_task_id=t.id)
                    """, letterNo, effectiveComment + "，同意转入第三方核查程序。", taskId);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("no", no);
        out.put("status", target);
        out.put("comment", effectiveComment);
        out.put("score", scored.score());
        if (scored.note() != null) {
            out.put("scoreNote", scored.note());
        }
        out.put("anomalyCount", anomalyCount);
        out.put("reviewedAt", LocalDateTime.now().toString());
        return Result.ok(out);
    }

    private static Long asLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value == null) {
            return null;
        }
        try {
            return Long.valueOf(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
