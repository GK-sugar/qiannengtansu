package com.qnct.controller.open;

import com.qnct.common.Result;
import com.qnct.entity.CarbonPassport;
import com.qnct.mapper.CarbonPassportMapper;
import com.qnct.mapper.CarbonReportMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 开放 API（仅作演示框架，scope=open:read 的 API Key 可访问）
 *   - 将来真正对外开放时：
 *     1) 每个 endpoint 增加 scope 白名单检查
 *     2) API Key 与客户系统签订 SLA
 *     3) 配额、审计日志上移到 Grafana 面板
 *   当前 v1 版本先提供：组织护照摘要 / 最新核算报告概要 / 因子查询。
 */
@RestController
@RequestMapping("/api/v1/open")
public class OpenApiController {

    @Qualifier("jdbcTemplate")
    private final JdbcTemplate jdbc;
    private final CarbonReportMapper reportMapper;

    public OpenApiController(JdbcTemplate jdbc, CarbonReportMapper reportMapper) {
        this.jdbc = jdbc;
        this.reportMapper = reportMapper;
    }

    /** 按 orgId 查最新 3 份碳足迹护照摘要 */
    @GetMapping("/passports/{orgId}")
    public Result<List<Map<String, Object>>> latestPassports(@PathVariable Long orgId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, passport_no, period_year, org_id, status, total_co2e, verify_hash, "
                        + "LEFT(create_time, 10) AS create_time "
                        + "FROM carbon_passport WHERE org_id = ? AND deleted = 0 ORDER BY period_year DESC, id DESC LIMIT 3", orgId);
        return Result.ok(rows);
    }

    /** 按护照号查最新核算报告概要 */
    @GetMapping("/reports/{orgId}")
    public Result<List<Map<String, Object>>> latestReports(@PathVariable Long orgId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, period, org_id, status, total_co2e, audit_status, "
                        + "LEFT(update_time, 10) AS update_time "
                        + "FROM carbon_report WHERE org_id = ? AND deleted = 0 ORDER BY period DESC LIMIT 5", orgId);
        return Result.ok(rows);
    }

    /** 国家/区域生效排放因子查询（可按 factor_year + geo_scope 过滤） */
    @GetMapping("/factors")
    public Result<List<Map<String, Object>>> factors(
            @RequestParam(required = false) Integer factorYear,
            @RequestParam(required = false) String geoScope,
            @RequestParam(required = false) String category) {
        StringBuilder sql = new StringBuilder(
                "SELECT id, factor_code, factor_name, category, factor_value, unit, scope, "
                        + "factor_year, geo_scope, source_org "
                        + "FROM emission_factor WHERE status='EFFECTIVE'");
        java.util.List<Object> args = new java.util.ArrayList<>();
        if (factorYear != null) { sql.append(" AND factor_year=?"); args.add(factorYear); }
        if (geoScope != null && !geoScope.isBlank()) { sql.append(" AND geo_scope=?"); args.add(geoScope); }
        if (category != null && !category.isBlank()) { sql.append(" AND category=?"); args.add(category); }
        sql.append(" ORDER BY factor_year DESC, id DESC LIMIT 200");
        return Result.ok(jdbc.queryForList(sql.toString(), args.toArray()));
    }

    /** CBAM 产品基准（CN 编码表） */
    @GetMapping("/cn-products")
    public Result<List<Map<String, Object>>> cnProducts(
            @RequestParam(required = false) String cnCode,
            @RequestParam(required = false) String industry) {
        StringBuilder sql = new StringBuilder("SELECT * FROM ref_cn_product WHERE enabled=1");
        java.util.List<Object> args = new java.util.ArrayList<>();
        if (cnCode != null && !cnCode.isBlank()) { sql.append(" AND cn_code LIKE ?"); args.add("%" + cnCode + "%"); }
        if (industry != null && !industry.isBlank()) { sql.append(" AND industry=?"); args.add(industry); }
        sql.append(" ORDER BY cn_code LIMIT 500");
        return Result.ok(jdbc.queryForList(sql.toString(), args.toArray()));
    }

    /** API Key 自检：当前调用信息 */
    @GetMapping("/me")
    public Result<Map<String, Object>> me() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("principal", auth != null ? auth.getPrincipal() : null);
        resp.put("authorities", auth != null ? auth.getAuthorities() : null);
        return Result.ok(resp);
    }
}
