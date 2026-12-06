package com.qnct.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * F6 初审评分：按企业 + 产品，用本期与上一期活动数据逐项求和后比对波动率；
 * 评分 = 波动未超阈值的可比项数 / 可比项数 × 100；无基准数据时返回空分值并说明原因。
 */
@Service
public class ReviewScoringService {

    private final JdbcTemplate jdbc;
    private final RuleEngineService rules;

    public ReviewScoringService(JdbcTemplate jdbc, RuleEngineService rules) {
        this.jdbc = jdbc;
        this.rules = rules;
    }

    public record Result(BigDecimal score, List<RuleEngineService.Anomaly> anomalies, String note) {
        public static Result none(String note) {
            return new Result(null, List.of(), note);
        }
    }

    public Result score(Long orgId, Long productId, String period) {
        if (orgId == null) {
            return Result.none("无企业信息");
        }
        String currentPeriod = period == null || period.isBlank()
                ? maxPeriod(orgId, productId, null)
                : period.trim();
        if (currentPeriod == null) {
            return Result.none("无核算周期");
        }
        Map<String, BigDecimal> current = sums(orgId, productId, currentPeriod);
        if (current.isEmpty()) {
            return Result.none("无本期活动数据");
        }
        String basePeriod = maxPeriod(orgId, productId, currentPeriod);
        if (basePeriod == null) {
            return Result.none("无历史基准期");
        }
        Map<String, BigDecimal> base = sums(orgId, productId, basePeriod);
        List<RuleEngineService.Indicator> indicators = new ArrayList<>();
        for (Map.Entry<String, BigDecimal> entry : current.entrySet()) {
            BigDecimal baseValue = base.get(entry.getKey());
            if (baseValue != null && baseValue.compareTo(BigDecimal.ZERO) != 0) {
                indicators.add(new RuleEngineService.Indicator(entry.getKey(), entry.getValue(), baseValue));
            }
        }
        if (indicators.isEmpty()) {
            return Result.none("无共同活动的基准数据");
        }
        List<RuleEngineService.Anomaly> anomalies = rules.check(indicators);
        BigDecimal score = BigDecimal.valueOf(indicators.size() - anomalies.size())
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(indicators.size()), 1, RoundingMode.HALF_UP);
        return new Result(score, anomalies, null);
    }

    private Map<String, BigDecimal> sums(Long orgId, Long productId, String period) {
        StringBuilder sql = new StringBuilder(
                "SELECT activity_name AS name, SUM(emission_co2e) AS total FROM ent_activity_data "
                        + "WHERE deleted=0 AND org_id=? AND period=? AND emission_co2e IS NOT NULL");
        List<Object> args = new ArrayList<>();
        args.add(orgId);
        args.add(period);
        if (productId != null) {
            sql.append(" AND product_id=?");
            args.add(productId);
        }
        sql.append(" GROUP BY activity_name");
        Map<String, BigDecimal> out = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbc.queryForList(sql.toString(), args.toArray())) {
            Object name = row.get("name");
            Object total = row.get("total");
            if (name == null || total == null) {
                continue;
            }
            out.put(String.valueOf(name),
                    total instanceof BigDecimal value ? value : new BigDecimal(total.toString()));
        }
        return out;
    }

    private String maxPeriod(Long orgId, Long productId, String before) {
        StringBuilder sql = new StringBuilder(
                "SELECT MAX(period) FROM ent_activity_data WHERE deleted=0 AND org_id=?");
        List<Object> args = new ArrayList<>();
        args.add(orgId);
        if (productId != null) {
            sql.append(" AND product_id=?");
            args.add(productId);
        }
        if (before != null) {
            sql.append(" AND period < ?");
            args.add(before);
        }
        List<String> rows = jdbc.queryForList(sql.toString(), String.class, args.toArray());
        return rows.isEmpty() ? null : rows.get(0);
    }
}
