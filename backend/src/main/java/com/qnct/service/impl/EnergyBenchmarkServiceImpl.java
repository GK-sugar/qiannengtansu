package com.qnct.service.impl;

import com.qnct.common.BizException;
import com.qnct.service.EnergyBenchmarkService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Service
public class EnergyBenchmarkServiceImpl implements EnergyBenchmarkService {

    private static final Logger log = LoggerFactory.getLogger(EnergyBenchmarkServiceImpl.class);

    /** GB/T 2589-2020 综合能耗计算通则：能源品种折标准煤系数（kgce/计量单位）。 */
    private static final List<CoalFactor> COAL_FACTORS = List.of(
            new CoalFactor("电力（外购）", "万kWh", new BigDecimal("1229.0")),
            new CoalFactor("电力（外购）", "kWh", new BigDecimal("0.1229")),
            new CoalFactor("原煤", "t", new BigDecimal("714.3")),
            new CoalFactor("洗精煤", "t", new BigDecimal("900.0")),
            new CoalFactor("精煤", "t", new BigDecimal("900.0")),
            new CoalFactor("焦炭", "t", new BigDecimal("971.4")),
            new CoalFactor("柴油", "t", new BigDecimal("1457.1")),
            new CoalFactor("汽油", "t", new BigDecimal("1471.4")),
            new CoalFactor("燃料油", "t", new BigDecimal("1428.6")),
            new CoalFactor("天然气", "千m3", new BigDecimal("1330.0")),
            new CoalFactor("天然气", "千m³", new BigDecimal("1330.0")),
            new CoalFactor("天然气", "m3", new BigDecimal("1.33")),
            new CoalFactor("蒸汽", "t", new BigDecimal("90.0")),
            new CoalFactor("热力", "GJ", new BigDecimal("34.12"))
    );

    @Qualifier("jdbcTemplate")
    private final JdbcTemplate jdbc;

    public EnergyBenchmarkServiceImpl(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Map<String, Object>> benchmarks(String industry, String product) {
        StringBuilder sql = new StringBuilder("SELECT * FROM energy_benchmark WHERE enabled=1");
        List<Object> args = new ArrayList<>();
        if (industry != null && !industry.isBlank()) { sql.append(" AND industry=?"); args.add(industry); }
        if (product != null && !product.isBlank()) { sql.append(" AND (product=? OR product IS NULL)"); args.add(product); }
        sql.append(" ORDER BY industry, product, metric");
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    @Override
    public Map<String, Object> benchmark(String industry, String product, String metric, double actual) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM energy_benchmark WHERE industry=? AND (product=? OR product IS NULL) AND metric=? AND enabled=1 ORDER BY product IS NULL, product LIMIT 1",
                industry, product, metric);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("industry", industry);
        out.put("product", product);
        out.put("metric", metric);
        out.put("actual", actual);
        if (rows.isEmpty()) {
            out.put("hit", false);
            out.put("level", "NO_BENCHMARK");
            out.put("msg", "该行业/产品/指标未配置能效基准");
            return out;
        }
        applyJudge(out, rows.get(0), actual);
        return out;
    }

    @Override
    public List<Map<String, Object>> benchmarkOrg(Long orgId) {
        return benchmarkOrg(orgId, null);
    }

    @Override
    public List<Map<String, Object>> benchmarkOrg(Long orgId, String period) {
        List<Map<String, Object>> org = jdbc.queryForList(
                "SELECT org_type, industry_type FROM sys_org WHERE id=? AND deleted=0", orgId);
        if (org.isEmpty()) return Collections.emptyList();
        Object industryObj = org.get(0).get("industry_type");
        if (industryObj == null || String.valueOf(industryObj).isBlank()) return Collections.emptyList();
        String rawIndustry = String.valueOf(industryObj);
        String industry = resolveIndustryCode(rawIndustry);
        List<Map<String, Object>> bmRows = benchmarks(industry, null);
        if (bmRows.isEmpty()) {
            Map<String, Object> none = new LinkedHashMap<>();
            none.put("industry", industry);
            none.put("rawIndustry", rawIndustry);
            none.put("actual", null);
            none.put("hit", false);
            none.put("level", "NO_BENCHMARK");
            none.put("levelLabel", "未配置行业基准");
            none.put("msg", "行业「" + rawIndustry + "」未匹配到能效基准（解析代码：" + industry + "）");
            return List.of(none);
        }
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> bm : bmRows) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("industry", industry);
            row.put("product", bm.get("product"));
            row.put("metric", bm.get("metric"));
            row.put("benchmark_value", bm.get("benchmark_value"));
            row.put("unit", bm.get("unit"));
            row.put("upper_alert", bm.get("upper_alert"));
            row.put("upper_warning", bm.get("upper_warning"));
            row.put("upper_blacklist", bm.get("upper_blacklist"));
            row.put("standard_code", bm.get("standard_code"));
            try {
                Actual actual = computeActual(orgId, bm, period);
                if (actual == null) {
                    row.put("actual", null);
                    row.put("hit", true);
                    row.put("level", "NO_DATA");
                    row.put("levelLabel", "无实际能耗数据");
                    row.put("msg", "未找到可对标的已录入能耗与产量数据，仅返回基准值");
                } else {
                    row.put("actual", actual.value());
                    row.put("actualPeriod", actual.period());
                    row.put("actualEnergyKgce", actual.energyKgce());
                    row.put("actualOutput", actual.outputQty());
                    row.put("actualBasis", actual.basis());
                    applyJudge(row, bm, actual.value().doubleValue());
                }
            } catch (BizException e) {
                // 受控业务提示（如折标系数缺失）可安全透出
                row.put("actual", null);
                row.put("hit", true);
                row.put("level", "NO_DATA");
                row.put("levelLabel", "实际值不可计算");
                row.put("msg", e.getMessage());
            } catch (RuntimeException e) {
                // 底层异常（SQL/表名/字段等）只记服务端日志，对外返回固定业务文案
                log.warn("能效对标实际值计算失败，industry={} product={} metric={} period={}",
                        industry, bm.get("product"), bm.get("metric"), period, e);
                row.put("actual", null);
                row.put("hit", true);
                row.put("level", "NO_DATA");
                row.put("levelLabel", "实际值不可计算");
                row.put("msg", "实际值不可计算，请检查能耗/产量数据");
            }
            list.add(row);
        }
        return list;
    }

    /** 行业中文名 → INDUSTRY_TYPE 字典代码；已是基准代码时直接使用。 */
    private String resolveIndustryCode(String raw) {
        if (!benchmarks(raw, null).isEmpty()) {
            return raw;
        }
        List<String> mapped = jdbc.queryForList(
                "SELECT item_value FROM sys_dict_item WHERE dict_code='INDUSTRY_TYPE' "
                        + "AND item_label=? AND enabled=1 LIMIT 1",
                String.class, raw);
        return mapped.isEmpty() ? raw : mapped.get(0);
    }

    private void applyJudge(Map<String, Object> out, Map<String, Object> bm, double actual) {
        double bench = ((Number) bm.get("benchmark_value")).doubleValue();
        double alert = bm.get("upper_alert") != null ? ((Number) bm.get("upper_alert")).doubleValue() : bench;
        double warn  = bm.get("upper_warning") != null ? ((Number) bm.get("upper_warning")).doubleValue() : bench * 1.2;
        double black = bm.get("upper_blacklist") != null ? ((Number) bm.get("upper_blacklist")).doubleValue() : bench * 1.5;
        out.put("hit", true);
        out.put("benchmark_value", bench);
        out.put("upper_alert", alert);
        out.put("upper_warning", warn);
        out.put("upper_blacklist", black);
        out.put("exceed_ratio", bench > 0 ? (actual - bench) / bench : 0);
        out.put("standard_code", bm.get("standard_code"));
        String level;
        if (actual <= alert) level = "BENCHMARK";
        else if (actual <= warn) level = "ATTENTION";
        else if (actual <= black) level = "WARNING";
        else level = "BLACKLIST";
        out.put("level", level);
        out.put("levelLabel", switch (level) {
            case "BENCHMARK" -> "标杆达标";
            case "ATTENTION" -> "关注告警";
            case "WARNING" -> "预警超标";
            case "BLACKLIST" -> "黑名单";
            default -> level;
        });
    }

    /**
     * 用企业真实活动数据计算单位产品综合能耗：
     *   综合能耗(kgce) = Σ 能源活动量 × GB/T 2589 折标系数；
     *   产量取 ent_product.annual_output（按产品大类别名匹配基准 product）。
     * 任一能源品种/单位缺少折标系数时整条指标返回不可计算，不使用估算值。
     */
    private Actual computeActual(Long orgId, Map<String, Object> bm, String period) {
        String year = resolveYear(orgId, period);
        if (year == null) return null;

        String productCode = bm.get("product") == null ? null : String.valueOf(bm.get("product"));
        String productLabel = null;
        if (productCode != null && !productCode.isBlank()) {
            List<String> labels = jdbc.queryForList(
                    "SELECT item_label FROM sys_dict_item WHERE dict_code='PRODUCT_CATEGORY' AND item_value=? AND enabled=1 LIMIT 1",
                    String.class, productCode);
            if (!labels.isEmpty()) productLabel = labels.get(0);
        }

        List<Map<String, Object>> products;
        if (productLabel != null) {
            products = jdbc.queryForList(
                    "SELECT COALESCE(SUM(annual_output),0) AS qty, MIN(function_unit) AS unit FROM ent_product "
                            + "WHERE org_id=? AND deleted=0 AND status='ENABLED' AND product_category=?",
                    orgId, productLabel);
        } else {
            products = jdbc.queryForList(
                    "SELECT COALESCE(SUM(annual_output),0) AS qty, MIN(function_unit) AS unit FROM ent_product "
                            + "WHERE org_id=? AND deleted=0 AND status='ENABLED'", orgId);
        }
        if (products.isEmpty() || products.get(0).get("qty") == null) return null;
        BigDecimal output = new BigDecimal(String.valueOf(products.get(0).get("qty")));
        if (output.signum() <= 0) return null;
        String outputUnit = products.get(0).get("unit") == null ? "1t" : String.valueOf(products.get(0).get("unit"));

        String like = year + "-%";
        List<Map<String, Object>> energy = Collections.emptyList();
        boolean productScoped = false;
        if (productLabel != null) {
            energy = jdbc.queryForList(
                    "SELECT activity_name, unit, SUM(quantity) AS qty FROM ent_activity_data "
                            + "WHERE org_id=? AND deleted=0 AND activity_type='ENERGY' AND period LIKE ? "
                            + "AND product_id IN (SELECT id FROM ent_product WHERE org_id=? AND deleted=0 AND product_category=?) "
                            + "GROUP BY activity_name, unit",
                    orgId, like, orgId, productLabel);
            productScoped = !energy.isEmpty();
        }
        if (energy.isEmpty()) {
            energy = jdbc.queryForList(
                    "SELECT activity_name, unit, SUM(quantity) AS qty FROM ent_activity_data "
                            + "WHERE org_id=? AND deleted=0 AND activity_type='ENERGY' AND period LIKE ? "
                            + "GROUP BY activity_name, unit",
                    orgId, like);
        }
        if (energy.isEmpty()) return null;

        BigDecimal kgce = BigDecimal.ZERO;
        for (Map<String, Object> row : energy) {
            String name = String.valueOf(row.get("activity_name"));
            String unit = String.valueOf(row.get("unit"));
            BigDecimal qty = new BigDecimal(String.valueOf(row.get("qty")));
            BigDecimal coefficient = coalCoefficient(name, unit);
            if (coefficient == null) {
                throw new BizException(400, "能源品种 " + name + "（" + unit + "）未配置 GB/T 2589 折标系数，无法自动计算");
            }
            kgce = kgce.add(qty.multiply(coefficient));
        }
        kgce = kgce.setScale(4, RoundingMode.HALF_UP);

        String metricUnit = bm.get("unit") == null ? "" : String.valueOf(bm.get("unit"));
        BigDecimal value = convertToMetric(kgce, output, outputUnit, metricUnit);
        if (value == null) {
            throw new BizException(400, "指标单位 " + metricUnit + " 暂不支持自动折算");
        }
        String basis = (productScoped ? "产品活动数据" : "全厂活动数据")
                + " 折标能耗 " + kgce.stripTrailingZeros().toPlainString() + " kgce ÷ 产量 "
                + output.stripTrailingZeros().toPlainString() + "（" + year + " 年）";
        return new Actual(value.setScale(4, RoundingMode.HALF_UP), kgce, output, year, basis);
    }

    private String resolveYear(Long orgId, String period) {
        if (period != null && period.length() >= 4) {
            String y = period.substring(0, 4);
            if (y.chars().allMatch(Character::isDigit)) return y;
        }
        List<String> periods = jdbc.queryForList(
                "SELECT MAX(period) FROM ent_activity_data WHERE org_id=? AND deleted=0 AND activity_type='ENERGY'",
                String.class, orgId);
        if (periods.isEmpty() || periods.get(0) == null || periods.get(0).length() < 4) return null;
        return periods.get(0).substring(0, 4);
    }

    /** kgce 与产量 → 基准指标单位（kgce/t、gce/kWh）。产量单位支持 t、万kWh、kWh。 */
    private BigDecimal convertToMetric(BigDecimal kgce, BigDecimal output, String outputUnit, String metricUnit) {
        String out = outputUnit == null ? "" : outputUnit.trim().toLowerCase(Locale.ROOT);
        if (metricUnit.startsWith("kgce/")) {
            BigDecimal tons = outputInTons(output, out);
            return tons == null || tons.signum() <= 0 ? null : kgce.divide(tons, 6, RoundingMode.HALF_UP);
        }
        if (metricUnit.startsWith("gce/")) {
            BigDecimal kwh = outputInKwh(output, out);
            return kwh == null || kwh.signum() <= 0 ? null : kgce.multiply(new BigDecimal("1000"))
                    .divide(kwh, 6, RoundingMode.HALF_UP);
        }
        return null;
    }

    private BigDecimal outputInTons(BigDecimal output, String unit) {
        if (unit.contains("万t") || unit.contains("万吨")) return output.multiply(new BigDecimal("10000"));
        if (unit.contains("kg")) return output.divide(new BigDecimal("1000"), 6, RoundingMode.HALF_UP);
        if (unit.endsWith("t") || unit.contains("吨")) return output;
        return null;
    }

    private BigDecimal outputInKwh(BigDecimal output, String unit) {
        if (unit.contains("万kwh")) return output.multiply(new BigDecimal("10000"));
        if (unit.contains("kwh")) return output;
        return null;
    }

    private BigDecimal coalCoefficient(String name, String unit) {
        if (name == null || unit == null) return null;
        for (CoalFactor factor : COAL_FACTORS) {
            if (factor.name().equals(name) && factor.unit().equals(unit)) {
                return factor.kgce();
            }
        }
        return null;
    }

    private record CoalFactor(String name, String unit, BigDecimal kgce) {
    }

    private record Actual(BigDecimal value, BigDecimal energyKgce, BigDecimal outputQty,
                          String period, String basis) {
    }
}
