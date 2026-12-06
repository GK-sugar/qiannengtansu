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
                    num(body.get("latitude")), num(body.get("longitude")), num(body.get("capacity")),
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
        m.put("note", "CBAM 2026-01-01 正式期；50 t/年以下豁免；CBAM 因子按欧盟年度表 2026 年 97.5% 退坡至 2034 年 0");
        return Result.ok(m);
    }

    @PostMapping("/declarations")
    public Result<Map<String, Object>> declare(@RequestBody Map<String, Object> body) {
        Long orgId = SecurityUtils.orgId();
        int year = num(body.get("periodYear")).intValue() == 0 ? 2026 : num(body.get("periodYear")).intValue();
        BigDecimal exportQty = num(body.get("exportQty"));
        BigDecimal direct = num(body.get("directEmission"));
        BigDecimal indirect = num(body.get("indirectEmission"));
        String cnCode = str(body.get("cnCode"));
        boolean includeIndirect = CarbonMath.includeIndirect(cnCode);
        BigDecimal embedded = direct.add(includeIndirect ? indirect : BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
        BigDecimal allowance = CarbonMath.cbamFactor(year);
        BigDecimal price = euaPrice();
        if (price == null) {
            return Result.fail(500, "未配置有效 EUA 参考价");
        }

        // 50 t 是“进口商年度累计”豁免线，不是单次申报线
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
        boolean exempt = annualExport.compareTo(new BigDecimal("50")) < 0;
        BigDecimal cost = exempt ? BigDecimal.ZERO : CarbonMath.cbamCost(embedded, year, price);

        jdbc.update("INSERT INTO ent_cbam_declaration (org_id,installation_id,period_year,cn_code,product_name,export_qty,direct_emission,indirect_emission,embedded_emission,free_allowance_pct,eua_price,certificate_cost,exempt,status) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                orgId, body.get("installationId"), year, cnCode, str(body.get("productName"), "出口产品"),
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

    /** EUA 参考价：取关税规则表当前有效值；未配置时返回空，不使用固定参考价。 */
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

    private BigDecimal num(Object v) {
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
