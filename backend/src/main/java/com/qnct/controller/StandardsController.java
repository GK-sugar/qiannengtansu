package com.qnct.controller;

import com.qnct.common.Result;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 标准与政策库：温室气体核算方法学（GB/T 32150/32151 等）、政策法规与合规日历。
 * 数据来自 Flyway V6 迁移，登录用户可读。
 */
@RestController
@RequestMapping("/api/v1/standards")
public class StandardsController {

    private final JdbcTemplate jdbc;

    public StandardsController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/methodologies")
    public Result<List<Map<String, Object>>> methodologies(@RequestParam(required = false) String category,
                                                           @RequestParam(required = false) String industry) {
        StringBuilder sql = new StringBuilder(
                "SELECT code, title, category, industry, publish_date AS publishDate, "
                        + "effective_date AS effectiveDate, summary, source FROM methodology_library WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (category != null && !category.isBlank()) {
            sql.append(" AND category = ?");
            args.add(category);
        }
        if (industry != null && !industry.isBlank()) {
            sql.append(" AND industry = ?");
            args.add(industry);
        }
        sql.append(" ORDER BY code");
        return Result.ok(jdbc.queryForList(sql.toString(), args.toArray()));
    }

    @GetMapping("/policies")
    public Result<List<Map<String, Object>>> policies(@RequestParam(required = false) String category) {
        StringBuilder sql = new StringBuilder(
                "SELECT doc_no AS docNo, title, issuer, publish_date AS publishDate, "
                        + "effective_date AS effectiveDate, category, summary, source_url AS sourceUrl "
                        + "FROM policy_document WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (category != null && !category.isBlank()) {
            sql.append(" AND category = ?");
            args.add(category);
        }
        sql.append(" ORDER BY COALESCE(effective_date, publish_date) DESC");
        return Result.ok(jdbc.queryForList(sql.toString(), args.toArray()));
    }

    @GetMapping("/calendar")
    public Result<List<Map<String, Object>>> calendar(@RequestParam(required = false) String periodType) {
        StringBuilder sql = new StringBuilder(
                "SELECT id, title, period_type AS periodType, deadline_md AS deadline, "
                        + "applicable_to AS applicableTo, basis, description, source_type AS sourceType "
                        + "FROM compliance_calendar WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (periodType != null && !periodType.isBlank()) {
            sql.append(" AND period_type = ?");
            args.add(periodType);
        }
        sql.append(" ORDER BY FIELD(period_type, 'MONTHLY', 'QUARTERLY', 'ANNUAL'), deadline_md");
        return Result.ok(jdbc.queryForList(sql.toString(), args.toArray()));
    }
}
