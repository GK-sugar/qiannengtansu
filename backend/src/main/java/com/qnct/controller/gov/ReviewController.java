package com.qnct.controller.gov;

import com.qnct.common.BizException;
import com.qnct.common.PageQuery;
import com.qnct.common.Result;
import com.qnct.config.RateLimit;
import com.qnct.security.DataScopeContext;
import com.qnct.service.LlmGateway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.ArrayList;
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

    public ReviewController(LlmGateway llm, JdbcTemplate jdbc) {
        this.llm = llm;
        this.jdbc = jdbc;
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
                           ELSE NULL
                       END AS period,
                       NULL AS score,
                       t.status, t.data_type AS dataType, t.source_biz_id AS sourceBizId,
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
        if ("flagged".equals(filter)) {
            where.append(" AND t.anomaly_count > 0");
        } else if ("passed".equals(filter)) {
            where.append(" AND t.status = 'PASSED'");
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
            return Result.ok(jdbc.queryForList(sql, args.toArray()));
        }
        PageQuery pq = PageQuery.of(page, size);
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + where, Long.class, args.toArray());
        List<Object> dataArgs = new ArrayList<>(args);
        dataArgs.add(pq.size());
        dataArgs.add(pq.offset());
        String sql = select + where + order + " LIMIT ? OFFSET ?";
        return Result.okPage(jdbc.queryForList(sql, dataArgs.toArray()), total == null ? 0 : total);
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

    @PostMapping("/{no}/pass")
    public Result<Map<String, Object>> pass(@PathVariable String no, @RequestBody Map<String, String> body) {
        return Result.ok(Map.of("no", no, "status", "PASSED", "comment", body.getOrDefault("comment", "初审通过")));
    }
}