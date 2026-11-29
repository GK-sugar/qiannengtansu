package com.qnct.controller.enterprise;

import com.qnct.common.Result;
import com.qnct.security.SecurityUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 企业端 · 碳账户与全国碳市场履约（G6.1 / G6.2 / G6.3）
 * 账户结余 = 年度配额 + CCER 抵消 − 实际排放；
 * 实际排放由 ent_activity_data 月度活动数据实时汇总（kg → t）。
 */
@RestController
@RequestMapping("/api/v1/enterprise/carbon-account")
public class CarbonAccountController {

    private final JdbcTemplate jdbc;

    public CarbonAccountController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/summary")
    public Result<Map<String, Object>> summary(@RequestParam(required = false) Integer year) {
        Long orgId = SecurityUtils.orgId(1001L);
        int y = year == null ? LocalDate.now().getYear() : year;
        BigDecimal actual = actualEmission(orgId, y);

        BigDecimal quota = BigDecimal.ZERO;
        BigDecimal ccer = BigDecimal.ZERO;
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT quota, ccer_offset FROM ent_carbon_account WHERE org_id=? AND period_year=? AND deleted=0", orgId, y);
            if (!rows.isEmpty()) {
                quota = toBig(rows.get(0).get("quota"));
                ccer = toBig(rows.get(0).get("ccer_offset"));
            }
        } catch (Exception ignored) {
        }
        BigDecimal balance = quota.add(ccer).subtract(actual).setScale(4, RoundingMode.HALF_UP);
        String status = balance.compareTo(BigDecimal.ZERO) > 0 ? "SURPLUS"
                : balance.compareTo(BigDecimal.ZERO) < 0 ? "DEFICIT" : "BALANCED";

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("year", y);
        out.put("quota", quota);
        out.put("actualEmission", actual);
        out.put("ccerOffset", ccer);
        out.put("balance", balance);
        out.put("complianceStatus", status);
        out.put("monthly", monthly(orgId, y));
        out.put("note", "全国碳市场扩围：钢铁/水泥/铝冶炼 2025 年纳入；配额清缴截止 12 月 31 日，CCER 抵消上限 5%");
        return Result.ok(out);
    }

    /** 设置年度配额 / CCER 抵消量（履约登记） */
    @PostMapping("/save")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        Long orgId = SecurityUtils.orgId(1001L);
        int year = toBig(body.get("year")).intValue() == 0 ? LocalDate.now().getYear() : toBig(body.get("year")).intValue();
        BigDecimal quota = toBig(body.get("quota"));
        BigDecimal ccerInput = toBig(body.get("ccerOffset"));
        BigDecimal actual = actualEmission(orgId, year);
        // 全国碳市场 CCER 抵消上限为实际排放的 5%
        BigDecimal ccerCap = actual.multiply(new BigDecimal("0.05")).setScale(4, RoundingMode.HALF_UP);
        BigDecimal ccer = ccerInput.min(ccerCap);
        BigDecimal balance = quota.add(ccer).subtract(actual).setScale(4, RoundingMode.HALF_UP);
        String status = balance.compareTo(BigDecimal.ZERO) > 0 ? "SURPLUS"
                : balance.compareTo(BigDecimal.ZERO) < 0 ? "DEFICIT" : "BALANCED";
        try {
            jdbc.update("INSERT INTO ent_carbon_account (org_id,period_year,quota,actual_emission,ccer_offset,balance,compliance_status) VALUES (?,?,?,?,?,?,?) "
                            + "ON DUPLICATE KEY UPDATE quota=VALUES(quota), actual_emission=VALUES(actual_emission), ccer_offset=VALUES(ccer_offset), balance=VALUES(balance), compliance_status=VALUES(compliance_status)",
                    orgId, year, quota, actual, ccer, balance, status);
        } catch (Exception e) {
            return Result.fail(500, "碳账户登记失败，请稍后重试");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("saved", true);
        out.put("year", year);
        out.put("actualEmission", actual);
        out.put("ccerCap", ccerCap);
        out.put("ccerCapped", ccerInput.compareTo(ccer) > 0);
        out.put("balance", balance);
        out.put("complianceStatus", status);
        return Result.ok(out);
    }

    /** 年度实际排放（tCO2e） */
    private BigDecimal actualEmission(Long orgId, int year) {
        try {
            BigDecimal kg = jdbc.queryForObject(
                    "SELECT COALESCE(SUM(emission_co2e),0) FROM ent_activity_data WHERE org_id=? AND period LIKE ? AND deleted=0",
                    BigDecimal.class, orgId, year + "%");
            return kg == null ? BigDecimal.ZERO : kg.divide(new BigDecimal("1000"), 4, RoundingMode.HALF_UP);
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    /** 月度排放序列（用于账户趋势图） */
    private List<Map<String, Object>> monthly(Long orgId, int year) {
        List<Map<String, Object>> list = new ArrayList<>();
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT period, COALESCE(SUM(emission_co2e),0)/1000 AS emission FROM ent_activity_data "
                            + "WHERE org_id=? AND period LIKE ? AND deleted=0 GROUP BY period ORDER BY period", orgId, year + "%");
            list.addAll(rows);
        } catch (Exception ignored) {
        }
        return list;
    }

    private BigDecimal toBig(Object v) {
        if (v == null) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(v.toString());
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }
}
