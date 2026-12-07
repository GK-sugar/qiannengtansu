package com.qnct.controller.open;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 开放 API（scope=open:read 的 API Key 可访问）
 * 按 API Key 所属 org 强制隔离：每个 Key 只能读自己机构的护照和报告。
 * admin 角色的 Key 不受机构限制（可按 path 里的 orgId 读任意机构）。
 */
@RestController
@RequestMapping("/api/v1/open")
public class OpenApiController {

    @Qualifier("jdbcTemplate")
    private final JdbcTemplate jdbc;

    public OpenApiController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private record KeyPrincipal(boolean admin, Long orgId) {}

    /** 从 SecurityContext 解析 API Key 身份；未绑定机构的普通 Key 直接拒绝（失败关闭） */
    private KeyPrincipal keyPrincipal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new BizException(401, "API Key 未认证");
        }
        boolean isAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equalsIgnoreCase(a.getAuthority())
                        || "ROLE_SUPER_ADMIN".equalsIgnoreCase(a.getAuthority()));
        if (isAdmin) return new KeyPrincipal(true, null);
        Object principal = auth.getPrincipal();
        if (principal instanceof Number n && n.longValue() > 0) {
            return new KeyPrincipal(false, n.longValue());
        }
        throw new BizException(403, "API Key 未绑定机构，禁止访问机构数据");
    }

    /** 按 orgId 查最新 3 份碳足迹护照摘要（非 admin Key 强制用 key 自己的 orgId） */
    @GetMapping("/passports/{orgId}")
    public Result<List<Map<String, Object>>> latestPassports(@PathVariable Long orgId) {
        KeyPrincipal key = keyPrincipal();
        if (!key.admin() && !key.orgId().equals(orgId)) {
            throw new BizException(403, "API Key 无权访问其他机构的数据");
        }
        Long target = key.admin() ? orgId : key.orgId();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, passport_no, YEAR(issue_time) AS period_year, org_id, status, total_co2e, "
                        + "hash_value AS verify_hash, product_name, standard, "
                        + "LEFT(create_time, 10) AS create_time "
                        + "FROM carbon_passport WHERE org_id = ? ORDER BY issue_time DESC, id DESC LIMIT 3", target);
        return Result.ok(rows);
    }

    /** 按护照号查最新核算报告概要（非 admin Key 强制用 key 自己的 orgId） */
    @GetMapping("/reports/{orgId}")
    public Result<List<Map<String, Object>>> latestReports(@PathVariable Long orgId) {
        KeyPrincipal key = keyPrincipal();
        if (!key.admin() && !key.orgId().equals(orgId)) {
            throw new BizException(403, "API Key 无权访问其他机构的数据");
        }
        Long target = key.admin() ? orgId : key.orgId();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, report_no, period, org_id, status, total_co2e, status AS audit_status, "
                        + "hash_value, LEFT(update_time, 10) AS update_time "
                        + "FROM carbon_report WHERE org_id = ? AND deleted = 0 AND status = 'PUBLISHED' "
                        + "ORDER BY period DESC, id DESC LIMIT 5", target);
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
        StringBuilder sql = new StringBuilder(
                "SELECT cn_code, product_name, industry, category, unit, cbam_phase1, "
                        + "benchmark_co2e, factor_year, source FROM ref_cn_product WHERE enabled=1");
        java.util.List<Object> args = new java.util.ArrayList<>();
        if (cnCode != null && !cnCode.isBlank()) { sql.append(" AND cn_code LIKE ?"); args.add("%" + cnCode + "%"); }
        if (industry != null && !industry.isBlank()) { sql.append(" AND industry LIKE ?"); args.add("%" + industry + "%"); }
        sql.append(" ORDER BY industry, cn_code LIMIT 200");
        return Result.ok(jdbc.queryForList(sql.toString(), args.toArray()));
    }
}
