package com.qnct.controller.enterprise;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.security.SecurityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private static final Logger log = LoggerFactory.getLogger(CarbonAccountController.class);

    private final JdbcTemplate jdbc;

    public CarbonAccountController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/summary")
    public Result<Map<String, Object>> summary(@RequestParam(required = false) Integer year) {
        Long orgId = SecurityUtils.orgId();
        int y = year == null ? LocalDate.now().getYear() : year;
        BigDecimal actual = actualEmission(orgId, y);

        BigDecimal quota = BigDecimal.ZERO;
        BigDecimal ccer = BigDecimal.ZERO;
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT quota, ccer_offset FROM ent_carbon_account WHERE org_id=? AND period_year=? AND deleted=0", orgId, y);
        if (!rows.isEmpty()) {
            quota = toBig(rows.get(0).get("quota"));
            ccer = toBig(rows.get(0).get("ccer_offset"));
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
        Long orgId = SecurityUtils.orgId();
        int year = resolveYear(body.get("year"));
        BigDecimal quota = requiredNonNegative(body.get("quota"), "年度配额 quota");
        BigDecimal ccerInput = requiredNonNegative(body.get("ccerOffset"), "CCER 抵消量 ccerOffset");
        BigDecimal actual = actualEmission(orgId, year);
        // 全国碳市场 CCER 抵消上限为实际排放的 5%
        BigDecimal ccerCap = actual.multiply(new BigDecimal("0.05")).setScale(4, RoundingMode.HALF_UP);
        BigDecimal ccer = ccerInput.min(ccerCap);
        BigDecimal balance = quota.add(ccer).subtract(actual).setScale(4, RoundingMode.HALF_UP);
        String status = balance.compareTo(BigDecimal.ZERO) > 0 ? "SURPLUS"
                : balance.compareTo(BigDecimal.ZERO) < 0 ? "DEFICIT" : "BALANCED";
        jdbc.update("INSERT INTO ent_carbon_account (org_id,period_year,quota,actual_emission,ccer_offset,balance,compliance_status) VALUES (?,?,?,?,?,?,?) "
                        + "ON DUPLICATE KEY UPDATE quota=VALUES(quota), actual_emission=VALUES(actual_emission), ccer_offset=VALUES(ccer_offset), balance=VALUES(balance), compliance_status=VALUES(compliance_status)",
                orgId, year, quota, actual, ccer, balance, status);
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

    /** 履约对账：缺口 = 实际排放 − 配额，CCER 按 5% 上限抵扣后计算需购买量与参考成本，并给出履约建议 */
    @GetMapping("/reconcile")
    public Result<Map<String, Object>> reconcile(@RequestParam(required = false) Integer year,
                                                 @RequestParam(required = false) BigDecimal price) {
        Long orgId = SecurityUtils.orgId();
        int y = year == null ? LocalDate.now().getYear() : year;
        BigDecimal actual = actualEmission(orgId, y);

        BigDecimal quota = BigDecimal.ZERO;
        BigDecimal ccer = BigDecimal.ZERO;
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT quota, ccer_offset FROM ent_carbon_account WHERE org_id=? AND period_year=? AND deleted=0", orgId, y);
        if (!rows.isEmpty()) {
            quota = toBig(rows.get(0).get("quota"));
            ccer = toBig(rows.get(0).get("ccer_offset"));
        }

        BigDecimal ccerCap = actual.multiply(new BigDecimal("0.05")).setScale(4, RoundingMode.HALF_UP);
        BigDecimal usableCcer = ccer.min(ccerCap);
        BigDecimal rawGap = actual.subtract(quota).setScale(4, RoundingMode.HALF_UP);
        BigDecimal netGap = actual.subtract(quota).subtract(usableCcer).setScale(4, RoundingMode.HALF_UP);

        BigDecimal unitPrice = price != null && price.compareTo(BigDecimal.ZERO) > 0
                ? price : configPrice();
        BigDecimal cost = netGap.max(BigDecimal.ZERO).multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);

        Map<String, Object> deadline = deadlineInfo();

        List<String> suggestions = new ArrayList<>();
        if (netGap.compareTo(BigDecimal.ZERO) > 0) {
            suggestions.add("本年度存在履约缺口 " + netGap.stripTrailingZeros().toPlainString() + " tCO₂e，按参考价 "
                    + unitPrice.stripTrailingZeros().toPlainString() + " 元/t 需购入配额约 "
                    + cost.divide(new BigDecimal("10000"), 2, RoundingMode.HALF_UP) + " 万元");
            suggestions.add("CCER 抵消已用 " + usableCcer.stripTrailingZeros().toPlainString() + " / 上限 "
                    + ccerCap.stripTrailingZeros().toPlainString() + " tCO₂e（实际排放的 5%）"
                    + (ccer.compareTo(ccerCap) < 0 ? "，剩余抵消空间可继续登记 CCER" : "，抵消空间已用满，缺口需以配额清缴"));
            suggestions.add("建议参考「能效对标」模块的单位产品能耗限额启动节能技改，从源头压降排放后再评估缺口");
        } else if (rawGap.compareTo(BigDecimal.ZERO) > 0) {
            suggestions.add("排放超出配额 " + rawGap.stripTrailingZeros().toPlainString()
                    + " tCO₂e，但已登记 CCER " + usableCcer.stripTrailingZeros().toPlainString()
                    + " tCO₂e 可覆盖缺口，暂无需购入配额");
        } else {
            suggestions.add("账户盈余 " + netGap.abs().stripTrailingZeros().toPlainString()
                    + " tCO₂e，可结转下一年度使用，暂无清缴压力");
        }
        if (deadline.get("daysLeft") instanceof Integer d && d >= 0 && d <= 90) {
            suggestions.add("距配额清缴截止（" + deadline.get("deadline") + "）还有 " + d + " 天，请提前安排购入与清缴");
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("year", y);
        out.put("quota", quota);
        out.put("actualEmission", actual);
        out.put("ccerOffset", ccer);
        out.put("ccerCap", ccerCap);
        out.put("usableCcer", usableCcer);
        out.put("rawGap", rawGap);
        out.put("netGap", netGap);
        out.put("unitPrice", unitPrice);
        out.put("estimatedCost", cost);
        out.put("complianceStatus", netGap.compareTo(BigDecimal.ZERO) > 0 ? "DEFICIT"
                : netGap.compareTo(BigDecimal.ZERO) < 0 ? "SURPLUS" : "BALANCED");
        out.put("deadline", deadline);
        out.put("suggestions", suggestions);
        out.put("note", "对账口径：缺口 = 实际排放 − 年度配额 − 可用 CCER（≤ 实际排放 5%）；参考价取 sys_config carbonaccount.cea_price_yuan（默认 90 元/t），可在页面手动覆盖");
        return Result.ok(out);
    }

    /** 参考 CEA 价（元/tCO2e）：sys_config 可配，缺省 90 */
    private BigDecimal configPrice() {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT config_value FROM sys_config WHERE config_key='carbonaccount.cea_price_yuan' LIMIT 1");
            if (!rows.isEmpty() && rows.get(0).get("config_value") != null) {
                return new BigDecimal(rows.get(0).get("config_value").toString());
            }
        } catch (Exception e) {
            log.warn("碳账户：CEA 参考价配置读取失败，使用默认 90 元/t", e);
        }
        return new BigDecimal("90");
    }

    /** 清缴截止节点：从 compliance_calendar 取「配额清缴履约」行 */
    private Map<String, Object> deadlineInfo() {
        Map<String, Object> out = new LinkedHashMap<>();
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT title, deadline_md FROM compliance_calendar WHERE title LIKE '%清缴%' LIMIT 1");
            if (!rows.isEmpty()) {
                String md = String.valueOf(rows.get(0).get("deadline_md"));
                LocalDate deadline = LocalDate.of(LocalDate.now().getYear(),
                        Integer.parseInt(md.substring(0, 2)), Integer.parseInt(md.substring(3, 5)));
                int daysLeft = (int) java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), deadline);
                out.put("title", rows.get(0).get("title"));
                out.put("deadline", deadline.toString());
                out.put("daysLeft", daysLeft);
            }
        } catch (Exception e) {
            log.warn("碳账户：履约截止日历读取失败，本次不展示截止节点", e);
        }
        return out;
    }

    /** 年度实际排放（tCO2e） */
    private BigDecimal actualEmission(Long orgId, int year) {
        BigDecimal kg = jdbc.queryForObject(
                "SELECT COALESCE(SUM(emission_co2e),0) FROM ent_activity_data WHERE org_id=? AND period LIKE ? AND deleted=0",
                BigDecimal.class, orgId, year + "%");
        return kg == null ? BigDecimal.ZERO : kg.divide(new BigDecimal("1000"), 4, RoundingMode.HALF_UP);
    }

    /** 月度排放序列（用于账户趋势图） */
    private List<Map<String, Object>> monthly(Long orgId, int year) {
        List<Map<String, Object>> list = new ArrayList<>();
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT period, COALESCE(SUM(emission_co2e),0)/1000 AS emission FROM ent_activity_data "
                            + "WHERE org_id=? AND period LIKE ? AND deleted=0 GROUP BY period ORDER BY period", orgId, year + "%");
            list.addAll(rows);
        } catch (Exception e) {
            log.warn("碳账户：月度排放序列读取失败，orgId={} year={}", orgId, year, e);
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

    private int resolveYear(Object raw) {
        if (raw == null || raw.toString().isBlank()) {
            return LocalDate.now().getYear();
        }
        try {
            int year = new BigDecimal(raw.toString().trim()).intValue();
            if (year < 2000 || year > 2100) {
                throw new BizException(400, "年度 year 必须在 2000 到 2100 之间");
            }
            return year;
        } catch (NumberFormatException e) {
            throw new BizException(400, "年度 year 必须是整数");
        }
    }

    private BigDecimal requiredNonNegative(Object raw, String label) {
        if (raw == null || raw.toString().isBlank()) {
            throw new BizException(400, label + " 必填");
        }
        BigDecimal value;
        try {
            value = new BigDecimal(raw.toString().trim());
        } catch (NumberFormatException e) {
            throw new BizException(400, label + " 必须是数字");
        }
        if (value.signum() < 0) {
            throw new BizException(400, label + " 不能为负数");
        }
        return value;
    }
}
