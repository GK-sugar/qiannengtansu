package com.qnct.controller.enterprise;

import com.qnct.common.Result;
import com.qnct.security.SecurityUtils;
import com.qnct.service.CreditScoreService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 企业端 · ESG 三栏披露（E 环境 / S 社会 / G 治理）：
 * 全部指标由真实业务表实时聚合，不做静态演示值；
 * 单块查询异常时跳过该块（对应维度记 0 并标注 unavailable），不影响整体披露框架。
 */
@RestController
@RequestMapping("/api/v1/enterprise/esg")
public class EsgController {

    private static final Logger log = LoggerFactory.getLogger(EsgController.class);

    private final JdbcTemplate jdbc;
    private final CreditScoreService credit;

    public EsgController(JdbcTemplate jdbc, CreditScoreService credit) {
        this.jdbc = jdbc;
        this.credit = credit;
    }

    @GetMapping("/overview")
    public Result<Map<String, Object>> overview(@RequestParam(required = false) Integer year) {
        Long orgId = SecurityUtils.orgId();
        int y = year == null ? java.time.LocalDate.now().getYear() : year;

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("year", y);
        out.put("E", environment(orgId, y));
        out.put("S", social(orgId, y));
        out.put("G", governance(orgId));
        out.put("note", "E 来自活动数据/碳账户/CBAM 证书实时聚合；S 来自供应链协同与整改闭环；G 来自信誉档案/预警/披露记录。数据缺失的维度显示为不可用，不填充演示值。");
        return Result.ok(out);
    }

    private Map<String, Object> environment(Long orgId, int y) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("available", false);
        try {
            List<Map<String, Object>> scopeRows = jdbc.queryForList(
                    "SELECT scope, COALESCE(SUM(emission_co2e),0)/1000 AS emission FROM ent_activity_data "
                            + "WHERE org_id=? AND period LIKE ? AND deleted=0 GROUP BY scope", orgId, y + "%");
            double total = 0;
            Map<String, BigDecimal> scopes = new LinkedHashMap<>();
            for (Map<String, Object> r : scopeRows) {
                BigDecimal v = toBig(r.get("emission"));
                scopes.put("范围" + r.get("scope"), v);
                total += v.doubleValue();
            }
            e.put("yearEmission", round(total, 2));
            e.put("scopes", scopes);
            e.put("available", total > 0);
        } catch (Exception ex) {
            log.warn("ESG 环境维度：活动排放聚合失败，orgId={} year={}", orgId, y, ex);
        }
        try {
            List<Map<String, Object>> acct = jdbc.queryForList(
                    "SELECT quota, actual_emission, ccer_offset, balance, compliance_status FROM ent_carbon_account "
                            + "WHERE org_id=? AND period_year=? AND deleted=0", orgId, y);
            if (!acct.isEmpty()) {
                e.put("quota", toBig(acct.get(0).get("quota")));
                e.put("actualEmission", toBig(acct.get(0).get("actual_emission")));
                e.put("ccerOffset", toBig(acct.get(0).get("ccer_offset")));
                e.put("complianceStatus", acct.get(0).get("compliance_status"));
            }
        } catch (Exception ex) {
            log.warn("ESG 环境维度：碳账户查询失败，orgId={} year={}", orgId, y, ex);
        }
        try {
            BigDecimal cbam = jdbc.queryForObject(
                    "SELECT COALESCE(SUM(volume_co2e),0)/1000 FROM cbam_certificate WHERE org_id=? AND status='ISSUED' AND deleted=0",
                    BigDecimal.class, orgId);
            if (cbam != null && cbam.compareTo(BigDecimal.ZERO) > 0) {
                e.put("cbamPurchased", cbam);
            }
        } catch (Exception ex) {
            log.warn("ESG 环境维度：CBAM 证书汇总失败，orgId={}", orgId, ex);
        }
        return e;
    }

    private Map<String, Object> social(Long orgId, int y) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("available", false);
        try {
            Long suppliers = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sc_supplier WHERE org_id=? AND deleted=0", Long.class, orgId);
            s.put("suppliers", suppliers == null ? 0 : suppliers);
            Long flows = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sc_material_flow WHERE org_id=? AND deleted=0", Long.class, orgId);
            s.put("materialFlows", flows == null ? 0 : flows);
            Long trips = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM ent_logistics_trip WHERE org_id=? AND deleted=0", Long.class, orgId);
            s.put("logisticsTrips", trips == null ? 0 : trips);
            Long tasks = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sc_collab_task WHERE org_id=? AND deleted=0", Long.class, orgId);
            s.put("collabTasks", tasks == null ? 0 : tasks);
            s.put("available", true);
        } catch (Exception ex) {
            log.warn("ESG 社会维度：供应链/物流统计失败，orgId={}", orgId, ex);
        }
        try {
            Long rectifyTotal = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM ent_rectify_issue WHERE org_id=? AND deleted=0", Long.class, orgId);
            Long rectifyClosed = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM ent_rectify_issue WHERE org_id=? AND deleted=0 AND status IN ('CLOSED','COMPLETED')",
                    Long.class, orgId);
            s.put("rectifyTotal", rectifyTotal == null ? 0 : rectifyTotal);
            s.put("rectifyClosed", rectifyClosed == null ? 0 : rectifyClosed);
            s.put("available", true);
        } catch (Exception ex) {
            log.warn("ESG 社会维度：整改闭环统计失败，orgId={}", orgId, ex);
        }
        return s;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> governance(Long orgId) {
        Map<String, Object> g = new LinkedHashMap<>();
        g.put("available", false);
        try {
            g.putAll(credit.profileForOrg(orgId, 30_000_000L));
            g.put("available", true);
        } catch (Exception ex) {
            log.warn("ESG 治理维度：信誉档案聚合失败，orgId={}", orgId, ex);
        }
        try {
            Long pendingAlerts = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM gov_anomaly_alert WHERE org_id=? AND status='PENDING'", Long.class, orgId);
            g.put("pendingAlerts", pendingAlerts == null ? 0 : pendingAlerts);
        } catch (Exception ex) {
            log.warn("ESG 治理维度：预警统计失败，orgId={}", orgId, ex);
        }
        try {
            Long passports = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM carbon_passport WHERE org_id=?", Long.class, orgId);
            g.put("passportCount", passports == null ? 0 : passports);
            Long reports = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM carbon_report WHERE org_id=? AND deleted=0", Long.class, orgId);
            g.put("reportCount", reports == null ? 0 : reports);
        } catch (Exception ex) {
            log.warn("ESG 治理维度：护照/报告统计失败，orgId={}", orgId, ex);
        }
        return g;
    }

    private static BigDecimal toBig(Object v) {
        if (v == null) return BigDecimal.ZERO;
        try {
            return new BigDecimal(v.toString());
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    private static double round(double v, int scale) {
        return BigDecimal.valueOf(v).setScale(scale, RoundingMode.HALF_UP).doubleValue();
    }
}
