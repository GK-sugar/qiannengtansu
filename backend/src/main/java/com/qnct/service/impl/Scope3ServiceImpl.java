package com.qnct.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.qnct.entity.ScMaterialFlow;
import com.qnct.entity.Scope3Rule;
import com.qnct.mapper.ScMaterialFlowMapper;
import com.qnct.mapper.Scope3RuleMapper;
import com.qnct.service.Scope3Service;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class Scope3ServiceImpl implements Scope3Service {

    private final ScMaterialFlowMapper flowMapper;
    private final Scope3RuleMapper ruleMapper;

    public Scope3ServiceImpl(ScMaterialFlowMapper flowMapper, Scope3RuleMapper ruleMapper) {
        this.flowMapper = flowMapper;
        this.ruleMapper = ruleMapper;
    }

    @Override
    public Map<String, Object> calculateScope3(Long orgId) {
        List<ScMaterialFlow> flows = flowMapper.selectList(new LambdaQueryWrapper<ScMaterialFlow>()
                .eq(ScMaterialFlow::getOrgId, orgId)
                .eq(ScMaterialFlow::getStatus, "CONFIRMED"));

        List<Scope3Rule> rules = ruleMapper.selectList(new LambdaQueryWrapper<Scope3Rule>()
                .eq(Scope3Rule::getEnabled, 1));
        Map<String, Scope3Rule> ruleByCategory = rules.stream()
                .collect(Collectors.toMap(
                        r -> r.getCategory().toLowerCase(),
                        r -> r,
                        (a, b) -> a));

        // 按 category 汇总总数量，用于 PHYSICAL/ECONOMIC 分摊
        Map<String, BigDecimal> categoryTotalQty = flows.stream()
                .collect(Collectors.groupingBy(
                        f -> guessCategory(f.getMaterialName(), ruleByCategory.keySet()),
                        Collectors.reducing(BigDecimal.ZERO, ScMaterialFlow::getQuantity, BigDecimal::add)));

        int updated = 0;
        BigDecimal totalAllocated = BigDecimal.ZERO;

        for (ScMaterialFlow flow : flows) {
            String category = guessCategory(flow.getMaterialName(), ruleByCategory.keySet());
            Scope3Rule rule = ruleByCategory.get(category.toLowerCase());
            BigDecimal allocated = BigDecimal.ZERO;

            if (rule != null) {
                switch (rule.getMethod()) {
                    case "AVERAGE":
                        // factor_value × quantity（"万kWh" 统一换算成 kWh 后再乘因子）
                        if (rule.getFactorValue() != null && flow.getQuantity() != null) {
                            BigDecimal qty = flow.getQuantity();
                            if (flow.getUnit() != null && flow.getUnit().contains("万")) {
                                qty = qty.multiply(BigDecimal.valueOf(10000));
                            }
                            allocated = rule.getFactorValue()
                                    .multiply(qty)
                                    .setScale(6, RoundingMode.HALF_UP);
                        }
                        break;
                    case "PHYSICAL":
                    case "ECONOMIC":
                    case "USER_ACTIVITY":
                        // 比例分摊：默认按本物料数量 × 因子 估算
                        BigDecimal totalQty = categoryTotalQty.getOrDefault(category, BigDecimal.ONE);
                        if (totalQty.compareTo(BigDecimal.ZERO) > 0 && flow.getQuantity() != null) {
                            BigDecimal ratio = flow.getQuantity().divide(totalQty, 8, RoundingMode.HALF_UP);
                            BigDecimal fallbackFactor = rule.getFactorValue() != null ? rule.getFactorValue()
                                    : defaultFactor(category);
                            allocated = ratio.multiply(fallbackFactor.multiply(totalQty))
                                    .setScale(6, RoundingMode.HALF_UP);
                        }
                        break;
                    default:
                        if (flow.getTransportDistance() != null) {
                            // 运输：F4 默认因子
                            double factor = factorForTransport(flow.getTransportMode());
                            double emission = flow.getQuantity() != null ? flow.getQuantity().doubleValue() * flow.getTransportDistance().doubleValue() * factor / 1000.0 : 0;
                            allocated = BigDecimal.valueOf(emission).setScale(6, RoundingMode.HALF_UP);
                        }
                }
            } else {
                // 无规则：若有运输距离则按 F4 粗略估算
                if (flow.getTransportDistance() != null && flow.getQuantity() != null) {
                    double factor = factorForTransport(flow.getTransportMode());
                    double emission = flow.getQuantity().doubleValue() * flow.getTransportDistance().doubleValue() * factor / 1000.0;
                    allocated = BigDecimal.valueOf(emission).setScale(6, RoundingMode.HALF_UP);
                }
            }

            flow.setAllocatedEmission(allocated);
            flowMapper.updateById(flow);
            updated++;
            totalAllocated = totalAllocated.add(allocated);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("updated", updated);
        out.put("totalAllocated", totalAllocated.setScale(6, RoundingMode.HALF_UP));
        out.put("ruleCount", rules.size());
        out.put("flowCount", flows.size());
        return out;
    }

    @Override
    public List<Map<String, Object>> getScope3Summary(Long orgId) {
        List<ScMaterialFlow> flows = flowMapper.selectList(new LambdaQueryWrapper<ScMaterialFlow>()
                .eq(ScMaterialFlow::getOrgId, orgId)
                .eq(ScMaterialFlow::getStatus, "CONFIRMED"));

        List<Scope3Rule> rules = ruleMapper.selectList(new LambdaQueryWrapper<Scope3Rule>()
                .eq(Scope3Rule::getEnabled, 1));
        Map<String, Scope3Rule> ruleByCategory = rules.stream()
                .collect(Collectors.toMap(
                        r -> r.getCategory().toLowerCase(),
                        r -> r,
                        (a, b) -> a));

        // 按 scope 子类别聚合
        Map<Integer, BigDecimal> scopeEmission = new LinkedHashMap<>();
        Map<Integer, BigDecimal> scopeQuantity = new LinkedHashMap<>();
        Map<Integer, String> scopeLabel = new LinkedHashMap<>();
        Map<Integer, String> scopeRuleDesc = new LinkedHashMap<>();

        for (ScMaterialFlow flow : flows) {
            String category = guessCategory(flow.getMaterialName(), ruleByCategory.keySet());
            Scope3Rule rule = ruleByCategory.get(category.toLowerCase());
            int scope = rule != null && rule.getScope() != null ? rule.getScope() : 1;
            BigDecimal emission = flow.getAllocatedEmission() != null
                    ? flow.getAllocatedEmission() : BigDecimal.ZERO;
            BigDecimal qty = flow.getQuantity() != null ? flow.getQuantity() : BigDecimal.ZERO;

            scopeEmission.merge(scope, emission, BigDecimal::add);
            scopeQuantity.merge(scope, qty, BigDecimal::add);
            scopeLabel.putIfAbsent(scope, scopeName(scope));
            scopeRuleDesc.putIfAbsent(scope, rule != null ? rule.getDescription() : "按物料类型默认估算");
        }

        List<Map<String, Object>> out = new ArrayList<>();
        for (Map.Entry<Integer, BigDecimal> e : scopeEmission.entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("scope", e.getKey());
            row.put("label", scopeLabel.get(e.getKey()));
            row.put("emission", e.getValue().setScale(6, RoundingMode.HALF_UP));
            row.put("quantity", scopeQuantity.getOrDefault(e.getKey(), BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP));
            row.put("activityUnit", "t");
            row.put("description", scopeRuleDesc.get(e.getKey()));
            out.add(row);
        }
        // 按 scope 排序
        out.sort(Comparator.comparingInt(m -> (Integer) m.get("scope")));
        return out;
    }

    /** 粗略根据物料名猜类别 */
    private String guessCategory(String material, Collection<String> categories) {
        if (material == null) return "GENERAL_SUPPLIER";
        String low = material.toLowerCase();
        if (low.contains("煤") && categories.contains("raw_coal")) return "RAW_COAL";
        if (low.contains("锂") && categories.contains("lithium_carbonate")) return "LITHIUM_CARBONATE";
        if (low.contains("前驱") && categories.contains("precursor")) return "PRECURSOR";
        if (low.contains("电") || low.contains("电力") || low.contains("电耗")) {
            if (categories.contains("electricity")) return "ELECTRICITY";
        }
        if (low.contains("运输") || low.contains("物流") || low.contains("货运")) {
            if (categories.contains("transport")) return "TRANSPORT";
        }
        if (low.contains("废") && categories.contains("waste")) return "WASTE";
        return "GENERAL_SUPPLIER";
    }

    private BigDecimal defaultFactor(String category) {
        switch (category.toUpperCase()) {
            case "RAW_COAL": return BigDecimal.valueOf(180);
            case "LITHIUM_CARBONATE": return BigDecimal.valueOf(480);
            case "PRECURSOR": return BigDecimal.valueOf(780);
            case "ELECTRICITY": return BigDecimal.valueOf(0.5703);
            case "TRANSPORT": return BigDecimal.valueOf(62);
            case "WASTE": return BigDecimal.valueOf(120);
            default: return BigDecimal.valueOf(50);
        }
    }

    private double factorForTransport(String mode) {
        if (mode == null) return 0.062;
        String m = mode.toLowerCase();
        if (m.contains("铁")) return 0.036;
        if (m.contains("水") || m.contains("海")) return 0.012;
        if (m.contains("空") || m.contains("航")) return 0.560;
        if (m.contains("管")) return 0.002;
        return 0.062;
    }

    private String scopeName(int scope) {
        switch (scope) {
            case 1: return "范围3-类别1：采购的商品和服务";
            case 2: return "范围3-类别2：资本货物";
            case 3: return "范围3-类别3：燃料相关活动";
            case 4: return "范围3-类别4：运输和配送";
            case 5: return "范围3-类别5：运营产生的废弃物";
            case 6: return "范围3-类别6：商务旅行";
            case 7: return "范围3-类别7：员工通勤";
            case 8: return "范围3-类别8：租赁资产";
            case 9: return "范围3-类别9：下游运输和配送";
            case 10: return "范围3-类别10：下游加工";
            case 11: return "范围3-类别11：售出产品的使用";
            case 12: return "范围3-类别12：售出产品的寿命终结处理";
            case 13: return "范围3-类别13：下游租赁资产";
            case 14: return "范围3-类别14：特许经营";
            case 15: return "范围3-类别15：投资";
            default: return "范围3-未分类";
        }
    }
}
