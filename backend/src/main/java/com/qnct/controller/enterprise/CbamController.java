package com.qnct.controller.enterprise;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.entity.NatTariffRule;
import com.qnct.mapper.NatTariffRuleMapper;
import com.qnct.security.SecurityUtils;
import com.qnct.util.CarbonMath;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 企业端 · CBAM 正式期申报（G3.1）与安装设施注册（G3.4）
 * 规则：出口量 <50 t/年豁免；CBAM 因子按欧盟年度表（2026 年 97.5% → 2034 年 0）；
 * 应购证书成本 = 隐含排放 × (1 − CBAM 因子) × EUA 参考价。
 */
@RestController
@RequestMapping("/api/v1/enterprise/cbam")
public class CbamController {

    private static final Logger log = LoggerFactory.getLogger(CbamController.class);

    private final JdbcTemplate jdbc;
    private final NatTariffRuleMapper tariffMapper;

    public CbamController(JdbcTemplate jdbc, NatTariffRuleMapper tariffMapper) {
        this.jdbc = jdbc;
        this.tariffMapper = tariffMapper;
    }

    @GetMapping("/installations")
    public Result<List<Map<String, Object>>> installations() {
        Long orgId = SecurityUtils.orgId();
        try {
            return Result.ok(jdbc.queryForList(
                    "SELECT * FROM ent_cbam_installation WHERE org_id=? AND deleted=0 ORDER BY id DESC", orgId));
        } catch (Exception e) {
            return Result.ok(List.of());
        }
    }

    @PostMapping("/installations")
    public Result<Map<String, Object>> saveInstallation(@RequestBody Map<String, Object> body) {
        Long orgId = SecurityUtils.orgId();
        String code = str(body.get("installationCode"));
        if (code.isBlank()) {
            code = "INST-" + System.currentTimeMillis() % 1000000;
        }
        try {
            jdbc.update("INSERT INTO ent_cbam_installation (org_id,installation_code,name,cn_code,country_region,latitude,longitude,capacity,process_route,parent_company,verifier,status) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
                    orgId, code, str(body.get("name"), "未命名设施"), str(body.get("cnCode")), str(body.get("countryRegion"), "中国"),
                    optionalRange(body.get("latitude"), "纬度 latitude", new BigDecimal("-90"), new BigDecimal("90")),
                    optionalRange(body.get("longitude"), "经度 longitude", new BigDecimal("-180"), new BigDecimal("180")),
                    optionalNonNegative(body.get("capacity"), "年产能 capacity"),
                    str(body.get("processRoute")), str(body.get("parentCompany")), str(body.get("verifier")), "REGISTERED");
        } catch (DuplicateKeyException e) {
            throw new BizException(409, "安装设施编号 " + code + " 已存在，请更换后重试");
        }
        return Result.ok(Map.of("saved", true, "installationCode", code));
    }

    @GetMapping("/declarations")
    public Result<List<Map<String, Object>>> declarations(@RequestParam(required = false) Integer year) {
        Long orgId = SecurityUtils.orgId();
        try {
            if (year == null) {
                return Result.ok(jdbc.queryForList(
                        "SELECT * FROM ent_cbam_declaration WHERE org_id=? AND deleted=0 ORDER BY id DESC LIMIT 60", orgId));
            }
            return Result.ok(jdbc.queryForList(
                    "SELECT * FROM ent_cbam_declaration WHERE org_id=? AND period_year=? AND deleted=0 ORDER BY id DESC", orgId, year));
        } catch (Exception e) {
            return Result.ok(List.of());
        }
    }

    /** 申报规则预览：某年度的免费配额比例、EUA 参考价、50t 豁免线 */
    @GetMapping("/rule")
    public Result<Map<String, Object>> rule(@RequestParam(defaultValue = "2026") int year) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("year", year);
        m.put("freeAllowancePct", CarbonMath.cbamFactor(year));
        m.put("euaPrice", euaPrice());
        m.put("exemptThreshold", 50);
        m.put("note", "CBAM 2026-01-01 正式期；50 t/年以下豁免仅适用钢铁、铝、化肥、水泥，电力与氢不适用；CBAM 因子按欧盟年度表 2026 年 97.5% 退坡至 2034 年 0");
        return Result.ok(m);
    }

    @PostMapping("/declarations")
    public Result<Map<String, Object>> declare(@RequestBody Map<String, Object> body) {
        Long orgId = SecurityUtils.orgId();
        int year = resolveYear(body.get("periodYear"));
        BigDecimal exportQty = requiredNonNegative(body.get("exportQty"), "出口量 exportQty");
        BigDecimal direct = requiredNonNegative(body.get("directEmission"), "直接排放 directEmission");
        BigDecimal indirect = requiredNonNegative(body.get("indirectEmission"), "间接排放 indirectEmission");
        Long installationId = null;
        Object rawInstallation = body.get("installationId");
        if (rawInstallation != null && !String.valueOf(rawInstallation).isBlank()) {
            try {
                installationId = Long.valueOf(String.valueOf(rawInstallation));
            } catch (NumberFormatException e) {
                return Result.fail(400, "安装设施 installationId 格式不正确");
            }
            Long owned = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM ent_cbam_installation WHERE id=? AND org_id=? AND deleted=0",
                    Long.class, installationId, orgId);
            if (owned == null || owned == 0) {
                return Result.fail(403, "无权引用其他企业的安装设施");
            }
        }
        String cnCode = str(body.get("cnCode"));
        boolean includeIndirect = CarbonMath.includeIndirect(cnCode);
        BigDecimal embedded = direct.add(includeIndirect ? indirect : BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
        BigDecimal allowance = CarbonMath.cbamFactor(year);
        BigDecimal price = euaPrice();
        if (price == null) {
            return Result.fail(500, "未配置有效 EUA 参考价");
        }

        // 50 t 是“进口商年度累计”豁免线，不是单次申报线；仅钢铁/铝/化肥/水泥适用，电力与氢除外
        BigDecimal priorExport = BigDecimal.ZERO;
        try {
            BigDecimal sum = jdbc.queryForObject(
                    "SELECT COALESCE(SUM(export_qty),0) FROM ent_cbam_declaration WHERE org_id=? AND period_year=? AND deleted=0",
                    BigDecimal.class, orgId, year);
            if (sum != null) {
                priorExport = sum;
            }
        } catch (Exception e) {
            log.warn("CBAM 申报：年度累计出口量查询失败，orgId={} year={}，本次按 0 计算", orgId, year, e);
        }
        BigDecimal annualExport = priorExport.add(exportQty);
        boolean exempt = deMinimisEligible(cnCode) && annualExport.compareTo(new BigDecimal("50")) < 0;
        BigDecimal cost = exempt ? BigDecimal.ZERO : CarbonMath.cbamCost(embedded, year, price);

        jdbc.update("INSERT INTO ent_cbam_declaration (org_id,installation_id,period_year,cn_code,product_name,export_qty,direct_emission,indirect_emission,embedded_emission,free_allowance_pct,eua_price,certificate_cost,exempt,status) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                orgId, installationId, year, cnCode, str(body.get("productName"), "出口产品"),
                exportQty, direct, indirect, embedded, allowance, price, cost, exempt ? 1 : 0, "DRAFT");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("saved", true);
        out.put("embeddedEmission", embedded);
        out.put("freeAllowancePct", allowance);
        out.put("euaPrice", price);
        out.put("annualExportQty", annualExport);
        out.put("exempt", exempt);
        out.put("indirectIncluded", includeIndirect);
        out.put("certificateCost", cost);
        return Result.ok(out);
    }

    /** 企业提交申报：DRAFT → SUBMITTED，进入国家级审核队列 */
    @PostMapping("/declarations/{id}/submit")
    public Result<Map<String, Object>> submitDeclaration(@PathVariable Long id) {
        Long orgId = SecurityUtils.orgId();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT status FROM ent_cbam_declaration WHERE id=? AND org_id=? AND deleted=0", id, orgId);
        if (rows.isEmpty()) {
            return Result.fail(404, "申报记录不存在或无权操作");
        }
        String status = rows.get(0).get("status") == null ? "" : String.valueOf(rows.get(0).get("status"));
        if ("SUBMITTED".equals(status)) {
            return Result.ok(Map.of("submitted", true, "id", id, "status", "SUBMITTED", "already", true));
        }
        if (!"DRAFT".equals(status)) {
            return Result.fail(409, "当前状态 " + status + " 不允许提交（仅 DRAFT 可提交）");
        }
        int n = jdbc.update(
                "UPDATE ent_cbam_declaration SET status='SUBMITTED', submit_time=NOW() "
                        + "WHERE id=? AND org_id=? AND deleted=0 AND status='DRAFT'", id, orgId);
        if (n == 0) {
            return Result.fail(409, "状态已变化，请刷新后重试");
        }
        return Result.ok(Map.of("submitted", true, "id", id, "status", "SUBMITTED"));
    }

    /** EUA 参考价：取关税规则表当前有效值；未配置时返回空，不使用固定参考价。 */
    /** (EU) 2025/2083：50t/年豁免仅适用钢铁、铝、化肥、水泥，电力与氢始终须申报。 */
    private boolean deMinimisEligible(String cnCode) {
        String code = cnCode == null ? "" : cnCode.trim();
        if (code.startsWith("2716") || code.startsWith("2804") || code.startsWith("2844")) {
            return false;
        }
        try {
            List<String> industries = jdbc.queryForList(
                    "SELECT industry FROM ref_cn_product WHERE cn_code=? LIMIT 1", String.class, code);
            if (!industries.isEmpty()) {
                String industry = industries.get(0);
                if ("POWER".equalsIgnoreCase(industry) || "HYDROGEN".equalsIgnoreCase(industry)) {
                    return false;
                }
            }
        } catch (Exception e) {
            log.warn("CBAM 豁免判断：CN 品类查询失败 cnCode={}，按需申报处理", code, e);
            return false;
        }
        return true;
    }

    private BigDecimal euaPrice() {
        List<NatTariffRule> rules = tariffMapper.selectList(new LambdaQueryWrapper<NatTariffRule>()
                .eq(NatTariffRule::getStatus, "ACTIVE"));
        BigDecimal price = null;
        for (NatTariffRule rule : rules) {
            if (rule.getTariffRate() != null && (price == null || rule.getTariffRate().compareTo(price) > 0)) {
                price = rule.getTariffRate();
            }
        }
        return price;
    }

    private String str(Object v) {
        return v == null ? "" : v.toString().trim();
    }

    private String str(Object v, String def) {
        String s = str(v);
        return s.isBlank() ? def : s;
    }

    private int resolveYear(Object raw) {
        if (raw == null || raw.toString().isBlank()) {
            return 2026;
        }
        try {
            int year = new BigDecimal(raw.toString().trim()).intValue();
            if (year < 2000 || year > 2100) {
                throw new BizException(400, "申报年度 periodYear 必须在 2000 到 2100 之间");
            }
            return year;
        } catch (NumberFormatException e) {
            throw new BizException(400, "申报年度 periodYear 必须是整数");
        }
    }

    private BigDecimal requiredNonNegative(Object raw, String label) {
        BigDecimal value = decimal(raw, label);
        if (value == null) {
            throw new BizException(400, label + " 必填");
        }
        if (value.signum() < 0) {
            throw new BizException(400, label + " 不能为负数");
        }
        return value;
    }

    private BigDecimal optionalNonNegative(Object raw, String label) {
        BigDecimal value = decimal(raw, label);
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value.signum() < 0) {
            throw new BizException(400, label + " 不能为负数");
        }
        return value;
    }

    private BigDecimal optionalRange(Object raw, String label, BigDecimal min, BigDecimal max) {
        BigDecimal value = decimal(raw, label);
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value.compareTo(min) < 0 || value.compareTo(max) > 0) {
            throw new BizException(400, label + " 超出允许范围");
        }
        return value;
    }

    private BigDecimal decimal(Object raw, String label) {
        if (raw == null || raw.toString().isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(raw.toString().trim());
        } catch (NumberFormatException e) {
            throw new BizException(400, label + " 必须是数字");
        }
    }
}
