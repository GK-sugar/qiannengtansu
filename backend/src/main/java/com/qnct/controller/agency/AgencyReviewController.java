package com.qnct.controller.agency;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.config.RateLimit;
import com.qnct.security.SecurityUtils;
import com.qnct.service.LlmGateway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/agency/review")
public class AgencyReviewController {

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
                       ar.conclusion, ar.review_comment, o.name AS org_name
                FROM agency_review ar
                JOIN passport_application pa ON pa.id = ar.application_id AND pa.deleted = 0
                JOIN sys_org o ON o.id = pa.org_id AND o.deleted = 0
                WHERE ar.agency_id = ?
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

    @PostMapping("/{no}/decide")
    public Result<Map<String, Object>> decide(@PathVariable String no, @RequestBody Map<String, String> body) {
        return Result.ok(Map.of("no", no, "decision", body.getOrDefault("decision", "PASS"),
                "comment", body.getOrDefault("comment", "")));
    }

    private Object readJson(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, Object.class);
        } catch (Exception e) {
            throw new BizException(500, "复核清单数据无法解析：" + e.getMessage());
        }
    }
}
