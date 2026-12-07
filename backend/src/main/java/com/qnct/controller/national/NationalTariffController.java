package com.qnct.controller.national;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.entity.NatTariffRule;
import com.qnct.mapper.NatTariffRuleMapper;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/national/tariff")
public class NationalTariffController {

    private final NatTariffRuleMapper tariffRuleMapper;

    public NationalTariffController(NatTariffRuleMapper tariffRuleMapper) {
        this.tariffRuleMapper = tariffRuleMapper;
    }

    @GetMapping("/rules")
    public Result<List<Map<String, Object>>> rules() {
        List<NatTariffRule> rows = tariffRuleMapper.selectList(new LambdaQueryWrapper<NatTariffRule>()
                .eq(NatTariffRule::getStatus, "ACTIVE").orderByAsc(NatTariffRule::getId));
        return Result.ok(rows.stream().map(rule -> {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("id", rule.getId());
            out.put("industry", rule.getIndustry());
            out.put("productScope", rule.getProductScope());
            out.put("tariffRate", rule.getTariffRate());
            out.put("freeAllowance", rule.getFreeAllowance());
            out.put("effectiveFrom", rule.getEffectiveFrom());
            out.put("note", rule.getNote());
            out.put("status", rule.getStatus());
            return out;
        }).toList());
    }

    @PostMapping("/rules")
    public Result<Map<String, Object>> addRule(@RequestBody Map<String, String> body) {
        NatTariffRule rule = new NatTariffRule();
        rule.setIndustry(requiredText(body.get("industry"), "行业"));
        rule.setProductScope(body.getOrDefault("productScope", ""));
        rule.setTariffRate(requiredDecimal(body.get("tariffRate"), "税率"));
        rule.setFreeAllowance(requiredDecimal(body.get("freeAllowance"), "免费配额"));
        if (rule.getTariffRate().compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException(400, "税率不能为负数");
        }
        if (rule.getFreeAllowance().compareTo(BigDecimal.ZERO) < 0
                || rule.getFreeAllowance().compareTo(new BigDecimal("100")) > 0) {
            throw new BizException(400, "免费配额必须在 0 到 100 之间");
        }
        try {
            rule.setEffectiveFrom(LocalDate.parse(body.getOrDefault("effectiveFrom", "")));
        } catch (Exception e) {
            throw new BizException(400, "生效日期格式应为 YYYY-MM-DD");
        }
        rule.setNote(body.getOrDefault("note", ""));
        rule.setStatus("ACTIVE");
        rule.setCreateTime(LocalDateTime.now());
        rule.setUpdateTime(LocalDateTime.now());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("industry", rule.getIndustry());
        out.put("tariffRate", rule.getTariffRate());
        out.put("freeAllowance", rule.getFreeAllowance());
        try {
            tariffRuleMapper.insert(rule);
            out.put("saved", true);
        } catch (Exception e) {
            out.put("saved", false);
        }
        out.put("id", rule.getId());
        return Result.ok(out);
    }

    @PostMapping("/impact")
    public Result<Map<String, Object>> impact(@RequestBody Map<String, String> body) {
        String industry = requiredText(body.get("industry"), "行业");
        BigDecimal emission = requiredDecimal(body.get("emissionPerTon"), "单位产品碳排放");
        BigDecimal quantity = requiredDecimal(body.get("exportQty"), "出口量");
        if (emission.compareTo(BigDecimal.ZERO) <= 0 || quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(400, "单位产品碳排放和出口量必须大于 0");
        }
        NatTariffRule rule = tariffRuleMapper.selectOne(new LambdaQueryWrapper<NatTariffRule>()
                .eq(NatTariffRule::getIndustry, industry)
                .eq(NatTariffRule::getStatus, "ACTIVE")
                .orderByDesc(NatTariffRule::getEffectiveFrom).last("LIMIT 1"));
        if (rule == null) {
            throw new BizException(400, "未配置该行业的有效关税规则");
        }

        BigDecimal totalEmission = emission.multiply(quantity).setScale(2, RoundingMode.HALF_UP);
        BigDecimal freePct = rule.getFreeAllowance().divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP);
        BigDecimal taxable = totalEmission.multiply(BigDecimal.ONE.subtract(freePct)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal amountEur = taxable.multiply(rule.getTariffRate()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal amountCny = amountEur.multiply(new BigDecimal("7.85")).setScale(2, RoundingMode.HALF_UP);
        BigDecimal perTonCny = amountCny.divide(quantity, 2, RoundingMode.HALF_UP);
        String risk = perTonCny.compareTo(new BigDecimal("120")) >= 0 ? "HIGH"
                : perTonCny.compareTo(new BigDecimal("40")) >= 0 ? "MEDIUM" : "LOW";
        String suggest = switch (risk) {
            case "HIGH" -> "碳成本已侵蚀出口毛利，建议优先采购绿电、切换低碳工艺并申请零碳追溯标识";
            case "MEDIUM" -> "建议建立一级供应商核算协同，按季度跟踪欧盟碳价与免费配额退坡";
            default -> "风险可控，持续维护 CBAM 报告即可";
        };

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("industry", industry);
        out.put("emissionPerTon", emission);
        out.put("exportQty", quantity);
        out.put("tariffRate", rule.getTariffRate());
        out.put("freeAllowance", rule.getFreeAllowance());
        out.put("totalEmission", totalEmission);
        out.put("taxableEmission", taxable);
        out.put("amountEur", amountEur);
        out.put("amountCny", amountCny);
        out.put("perTonCny", perTonCny);
        out.put("risk", risk);
        out.put("suggest", suggest);
        return Result.ok(out);
    }

    private String requiredText(String value, String field) {
        if (value == null || value.isBlank()) throw new BizException(400, field + "不能为空");
        return value.trim();
    }

    private BigDecimal requiredDecimal(String value, String field) {
        if (value == null || value.isBlank()) throw new BizException(400, field + "不能为空");
        try {
            return new BigDecimal(value.trim());
        } catch (NumberFormatException e) {
            throw new BizException(400, field + "必须是有效数字");
        }
    }
}
