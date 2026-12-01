package com.qnct.controller.national;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 国家级审批部门 · 宏观预测驾驶舱
 *   - 全国表观排放历史来自 CEADs 公开清单（1997-2022，单位 Mt，除以 100 换算为亿吨）
 *   - 预测曲线为基于真实历史的线性外推 + 政策情景假设，不伪装成统计数据
 *   - 行业结构由 CEADs 国家分部门清单（Scope 1）按最新年度汇总，省级排行来自省级表观清单
 */
@RestController
@RequestMapping("/api/v1/national/forecast")
public class NationalForecastController {

    private static final String SOURCE = "CEADs 中国碳核算数据库（1997-2022）";
    private static final String UNIT = "亿吨 CO₂";

    private static final List<String> CATEGORY_ORDER = List.of("电力", "工业", "交通", "建筑", "农业", "其他");
    private static final List<String> OTHER_SECTORS = List.of(
            "Wholesale, Retail Trade and Catering Services", "Others", "Urban", "Rural");

    private final JdbcTemplate jdbc;

    public NationalForecastController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 全国宏观驾驶舱：真实历史 + 模型外推 + 行业结构 + 数据驱动结论 */
    @GetMapping("/macro")
    public Result<Map<String, Object>> macro() {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT year, emission_mt FROM nat_emission_year ORDER BY year");
        if (rows.isEmpty()) {
            throw new BizException(503, "全国排放数据尚未导入");
        }

        int total = rows.size();
        int from = Math.max(0, total - 8);
        List<Map<String, Object>> window = rows.subList(from, total);
        List<String> years = new ArrayList<>();
        List<Double> history = new ArrayList<>();
        for (Map<String, Object> row : window) {
            years.add(String.valueOf(((Number) row.get("year")).intValue()));
            history.add(toYiDun(row.get("emission_mt")));
        }

        int n = history.size();
        double sx = 0, sy = 0, sxy = 0, sxx = 0;
        for (int i = 0; i < n; i++) {
            sx += i;
            sy += history.get(i);
            sxy += i * history.get(i);
            sxx += i * i;
        }
        double slope = (n * sxy - sx * sy) / (n * sxx - sx * sx);
        double intercept = (sy - slope * sx) / n;

        int lastYear = Integer.parseInt(years.get(n - 1));
        List<String> forecastYears = new ArrayList<>();
        List<Double> baseline = new ArrayList<>();
        List<Double> policy = new ArrayList<>();
        List<Double> upper = new ArrayList<>();
        List<Double> lower = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            double base = intercept + slope * (n + i);
            double policyValue = base * Math.pow(0.979, i + 1);
            forecastYears.add(String.valueOf(lastYear + 1 + i));
            baseline.add(round2(base));
            policy.add(round2(policyValue));
            upper.add(round2(base * 1.04));
            lower.add(round2(policyValue * 0.97));
        }

        Map<String, Object> peak = rows.stream()
                .max(Comparator.comparingDouble(r -> ((Number) r.get("emission_mt")).doubleValue()))
                .orElseThrow();

        int latestYear = ((Number) rows.get(total - 1).get("year")).intValue();
        double latest = toYiDun(rows.get(total - 1).get("emission_mt"));
        double previous = total >= 2 ? toYiDun(rows.get(total - 2).get("emission_mt")) : latest;
        double yoy = previous > 0 ? (latest - previous) / previous * 100 : 0;

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("years", years);
        m.put("history", history);
        m.put("forecastYears", forecastYears);
        m.put("baseline", baseline);
        m.put("policy", policy);
        m.put("upper", upper);
        m.put("lower", lower);
        m.put("unit", UNIT);
        m.put("model", "CEADs 1997–2022 线性外推 + 政策情景（-2.1%/年，假设）");
        m.put("source", SOURCE);
        m.put("peakYear", String.valueOf(peak.get("year")));
        m.put("peakValue", round2(toYiDun(peak.get("emission_mt"))) + " 亿吨");
        m.put("target2030", "国家现行目标为碳排放强度较 2005 年下降 65% 以上，未设绝对排放总量目标");
        m.put("sectors", sectors(latestYear));
        m.put("conclusion", conclusions(latestYear, latest, yoy, peak));
        return Result.ok(m);
    }

    /** 省域排放排行：最新年度总量与同比，全部来自省级表观清单 */
    @GetMapping("/regional")
    public Result<Map<String, Object>> regional() {
        Integer latestYear = jdbc.queryForObject("SELECT MAX(year) FROM prov_emission_year", Integer.class);
        if (latestYear == null) {
            throw new BizException(503, "省级排放数据尚未导入");
        }
        List<Map<String, Object>> current = jdbc.queryForList(
                "SELECT province, emission_mt FROM prov_emission_year WHERE year = ?", latestYear);
        List<Map<String, Object>> previous = jdbc.queryForList(
                "SELECT province, emission_mt FROM prov_emission_year WHERE year = ?", latestYear - 1);
        Map<String, Double> prevByProvince = new LinkedHashMap<>();
        for (Map<String, Object> row : previous) {
            prevByProvince.put(String.valueOf(row.get("province")), toMt(row.get("emission_mt")));
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> row : current) {
            String name = String.valueOf(row.get("province"));
            double value = toMt(row.get("emission_mt"));
            Double prev = prevByProvince.get(name);
            double change = prev == null || prev <= 0 ? 0 : (value - prev) / prev * 100;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", name);
            item.put("total", round2(value / 100));
            item.put("trend", (change >= 0 ? "+" : "") + BigDecimal.valueOf(change)
                    .setScale(1, RoundingMode.HALF_UP) + "%");
            item.put("dir", change >= 0 ? "up" : "down");
            rows.add(item);
        }
        rows.sort(Comparator.comparingDouble(r -> -((Number) r.get("total")).doubleValue()));
        if (rows.size() > 10) {
            rows = new ArrayList<>(rows.subList(0, 10));
        }

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("rows", rows);
        m.put("updatedAt", latestYear + " 年度 · CEADs 表观清单");
        return Result.ok(m);
    }

    private Map<String, Object> sectors(int year) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT sector, emission_mt FROM nat_sector_emission WHERE year = ?", year);
        Map<String, Double> sums = new LinkedHashMap<>();
        for (String category : CATEGORY_ORDER) {
            sums.put(category, 0.0);
        }
        double total = 0;
        for (Map<String, Object> row : rows) {
            double value = toMt(row.get("emission_mt"));
            String category = categoryOf(String.valueOf(row.get("sector")));
            sums.merge(category, value, Double::sum);
            total += value;
        }
        Map<String, Object> sectors = new LinkedHashMap<>();
        List<String> names = new ArrayList<>();
        List<Double> values = new ArrayList<>();
        if (total > 0) {
            for (String category : CATEGORY_ORDER) {
                names.add(category);
                values.add(round1(sums.get(category) / total * 100));
            }
        }
        sectors.put("names", names);
        sectors.put("values", values);
        sectors.put("year", String.valueOf(year));
        return sectors;
    }

    private List<String> conclusions(int year, double latest, double yoy, Map<String, Object> peak) {
        List<String> list = new ArrayList<>();
        list.add("数据来源：" + SOURCE + "，表观排放口径（化石燃料燃烧 + 水泥工艺），原始单位 Mt 已换算为亿吨。");
        list.add("全国表观排放峰值出现在 " + peak.get("year") + " 年，为 "
                + round2(toYiDun(peak.get("emission_mt"))) + " 亿吨 CO₂。");
        list.add(year + " 年全国排放 " + round2(latest) + " 亿吨，同比 "
                + (yoy >= 0 ? "+" : "") + round1(yoy) + "%。");
        List<Map<String, Object>> top = jdbc.queryForList(
                "SELECT province FROM prov_emission_year WHERE year = ? ORDER BY emission_mt DESC LIMIT 3", year);
        if (!top.isEmpty()) {
            list.add("排放总量前三省份：" + top.stream().map(r -> String.valueOf(r.get("province")))
                    .reduce((a, b) -> a + "、" + b).orElse("") + "（" + year + " 年，省级表观清单）。");
        }
        list.add("省级表观清单存在跨省煤炭调运与电力热力重复核算，省份合计高于全国总量，省域排名仅反映该清单口径。");
        list.add("预测曲线为基于真实历史的模型外推与情景假设，不代表官方统计或承诺。");
        return list;
    }

    private static String categoryOf(String sector) {
        if (sector.startsWith("Production and Supply of Electric Power")) {
            return "电力";
        }
        if (sector.startsWith("Transportation, Storage")) {
            return "交通";
        }
        if ("Construction".equals(sector)) {
            return "建筑";
        }
        if (sector.startsWith("Farming, Forestry")) {
            return "农业";
        }
        if (OTHER_SECTORS.contains(sector)) {
            return "其他";
        }
        return "工业";
    }

    private static double toMt(Object value) {
        return value == null ? 0 : ((Number) value).doubleValue();
    }

    private static double toYiDun(Object mt) {
        return round2(toMt(mt) / 100);
    }

    private static double round1(double v) {
        return BigDecimal.valueOf(v).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    private static double round2(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
