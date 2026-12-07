package com.qnct.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.common.BizException;
import com.qnct.entity.EntActivityData;
import com.qnct.entity.EntRectifyIssue;
import com.qnct.entity.FinCreditProfile;
import com.qnct.entity.GovAnomalyAlert;
import com.qnct.mapper.CarbonPassportMapper;
import com.qnct.mapper.EntActivityDataMapper;
import com.qnct.mapper.EntRectifyIssueMapper;
import com.qnct.mapper.FinCreditProfileMapper;
import com.qnct.mapper.GovAnomalyAlertMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 绿色金融：F7 企业低碳信誉分 + F8 预授信额度。
 * 正式评分直接读取活动数据（完整度/稳定性）、异常预警（历史合规）、整改闭环（履约），
 * 结果回写 fin_credit_profile 作为档案快照；数据不足时拒绝生成评分。
 */
@Slf4j
@Service
public class CreditScoreService {

    private final EntActivityDataMapper activityMapper;
    private final GovAnomalyAlertMapper alertMapper;
    private final EntRectifyIssueMapper issueMapper;
    private final CarbonPassportMapper passportMapper;
    private final FinCreditProfileMapper profileMapper;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbc;

    public CreditScoreService(EntActivityDataMapper activityMapper, GovAnomalyAlertMapper alertMapper,
                              EntRectifyIssueMapper issueMapper, CarbonPassportMapper passportMapper,
                              FinCreditProfileMapper profileMapper, ObjectMapper objectMapper,
                              JdbcTemplate jdbc) {
        this.activityMapper = activityMapper;
        this.alertMapper = alertMapper;
        this.issueMapper = issueMapper;
        this.passportMapper = passportMapper;
        this.profileMapper = profileMapper;
        this.objectMapper = objectMapper;
        this.jdbc = jdbc;
    }

    /** F7：信誉分 = 合规得分×0.3 + 数据质量×0.25 + 减排绩效×0.25 + 履约记录×0.2 */
    public int score(int compliance, int dataQuality, int reduction, int fulfillment) {
        double s = compliance * 0.3 + dataQuality * 0.25 + reduction * 0.25 + fulfillment * 0.2;
        return Math.min(100, Math.max(0, (int) Math.round(s)));
    }

    /** F8：预授信 = 年营收基数 × 信誉分/100 × 0.8 */
    public long creditLimit(long annualBase, int score) {
        return Math.round(annualBase * (score / 100.0) * 0.8);
    }

    public Map<String, Object> profile(int compliance, int dataQuality, int reduction, int fulfillment, long annualBase) {
        int s = score(compliance, dataQuality, reduction, fulfillment);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("score", s);
        m.put("creditLimit", creditLimit(annualBase, s));
        Map<String, Object> radar = new LinkedHashMap<>();
        radar.put("合规", compliance);
        radar.put("数据质量", dataQuality);
        radar.put("减排绩效", reduction);
        radar.put("履约", fulfillment);
        m.put("radar", radar);
        return m;
    }

    /** 按企业实时数据评分（前端 finance 页使用）；基准额度取真实档案或同行业已配置值，不写死基数。 */
    public Map<String, Object> profileForOrg(Long orgId) {
        BigDecimal baseQuotaWan = resolveBaseQuotaWan(orgId);
        List<EntActivityData> rows = activityMapper.selectList(new LambdaQueryWrapper<EntActivityData>()
                .eq(EntActivityData::getOrgId, orgId)
                .orderByDesc(EntActivityData::getPeriod)
                .last("limit 2000"));
        if (rows.isEmpty()) {
            throw new BizException("数据不足，无法生成信誉分");
        }

        int completeness = 0;
        int timeliness = 0;
        int stability = 0;
        int compliance = 0;
        int fulfillment = 0;

        {
            List<String> periods = new ArrayList<>(rows.stream()
                    .map(EntActivityData::getPeriod)
                    .filter(p -> p != null && !p.isBlank())
                    .distinct().toList());
            periods.sort(String::compareTo);
            // 数据完整度：近 3 个核算期是否连续上报（与填报周期节奏一致）
            int recent = Math.min(3, periods.size());
            completeness = clamp((int) Math.round(100.0 * recent / 3), 0, 100);

            long filled = rows.stream().filter(r -> r.getEmissionCo2e() != null).count();
            completeness = (int) Math.round(completeness * 0.7 + filled * 100.0 / rows.size() * 0.3);

            long confirmed = rows.stream().filter(r -> "CONFIRMED".equals(r.getDataStatus())
                    || "VERIFIED".equals(r.getDataStatus())).count();
            timeliness = clamp((int) Math.round(confirmed * 100.0 / rows.size()), 40, 100);

            Map<String, BigDecimal> byPeriod = new TreeMap<>();
            for (EntActivityData r : rows) {
                if (r.getPeriod() != null) {
                    byPeriod.merge(r.getPeriod(),
                            r.getEmissionCo2e() == null ? BigDecimal.ZERO : r.getEmissionCo2e(), BigDecimal::add);
                }
            }
            // 稳定性只比较已结束月份，避免当月未结数据造成虚高波动
            String current = LocalDate.now().toString().substring(0, 7);
            List<BigDecimal> totals = byPeriod.entrySet().stream()
                    .filter(e -> !e.getKey().equals(current))
                    .map(Map.Entry::getValue).toList();
            if (totals.size() >= 2) {
                double changeSum = 0;
                int changeCount = 0;
                for (int i = 1; i < totals.size(); i++) {
                    BigDecimal prev = totals.get(i - 1);
                    if (prev.compareTo(BigDecimal.ZERO) > 0) {
                        changeSum += Math.abs(totals.get(i).subtract(prev).doubleValue() / prev.doubleValue());
                        changeCount++;
                    }
                }
                if (changeCount == 0) {
                    throw new BizException("可比核算期不足，无法计算稳定性");
                }
                double avgChange = changeSum / changeCount;
                stability = clamp((int) Math.round(100 - avgChange * 120), 55, 100);
            } else {
                throw new BizException("至少需要两个核算期才能生成信誉分");
            }
        }

        long openAlerts = alertMapper.selectCount(new LambdaQueryWrapper<GovAnomalyAlert>()
                .eq(GovAnomalyAlert::getOrgId, orgId)
                .eq(GovAnomalyAlert::getStatus, "PENDING"));
        List<EntRectifyIssue> issues = issueMapper.selectList(new LambdaQueryWrapper<EntRectifyIssue>()
                .eq(EntRectifyIssue::getOrgId, orgId));
        long openIssues = issues.stream().filter(issue -> !isClosed(issue.getStatus())).count();
        long closedIssues = issues.stream().filter(issue -> isClosed(issue.getStatus())).count();
        compliance = clamp((int) Math.round(100 - openAlerts * 7 - openIssues * 5), 45, 100);
        if (openIssues + closedIssues > 0) {
            fulfillment = clamp((int) Math.round(closedIssues * 100.0 / (openIssues + closedIssues)), 40, 100);
        }

        int s = (int) Math.round(completeness * 0.4 + timeliness * 0.25 + stability * 0.2 + compliance * 0.15);
        String level = s >= 90 ? "AAA" : s >= 80 ? "AA" : s >= 70 ? "A" : "B";
        double k = s >= 90 ? 1.0 : s >= 80 ? 0.85 : s >= 70 ? 0.7 : 0.5;
        BigDecimal baseQuota = baseQuotaWan.setScale(2, RoundingMode.HALF_UP);
        BigDecimal creditQuota = baseQuota.multiply(BigDecimal.valueOf(k)).setScale(2, RoundingMode.HALF_UP);
        long limit = creditQuota.multiply(new BigDecimal("10000")).longValue();

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("数据完整度", completeness);
        detail.put("及时提交率", timeliness);
        detail.put("核算稳定性", stability);
        detail.put("历史合规", compliance);

        Map<String, Object> radar = new LinkedHashMap<>();
        radar.put("合规", compliance);
        radar.put("数据质量", completeness);
        radar.put("减排绩效", stability);
        radar.put("履约", fulfillment);

        Long passportRowCount = passportMapper.selectCount(new LambdaQueryWrapper<com.qnct.entity.CarbonPassport>()
                .eq(com.qnct.entity.CarbonPassport::getOrgId, orgId));
        int passportCount = passportRowCount == null ? 0 : passportRowCount.intValue();

        saveProfile(orgId, s, level, detail, baseQuota, creditQuota, rows.size(), passportCount);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("orgId", orgId);
        m.put("score", s);
        m.put("level", level);
        m.put("creditLimit", limit);
        m.put("baseQuotaWan", baseQuota);
        m.put("creditQuotaWan", creditQuota);
        m.put("historyCount", rows.size());
        // 注意：后端返回给前端仍用 applyCount（保持旧字段兼容），实际含义 = 历史护照数量
        m.put("applyCount", passportCount);
        m.put("calcTime", LocalDateTime.now());
        m.put("radar", radar);
        m.put("detail", detail);
        m.put("levelCoefficient", k);
        m.put("formula", "F7 S = 40×完整度 + 25×及时性 + 20×稳定性 + 15×历史合规；F8 Q = Q基准 × k等级");
        return m;
    }

    /** 基准额度（万元）：优先取本企业档案，其次取同行业已配置档案均值；均无则拒绝生成。 */
    private BigDecimal resolveBaseQuotaWan(Long orgId) {
        List<BigDecimal> own = jdbc.queryForList(
                "SELECT base_quota FROM fin_credit_profile WHERE org_id=? AND base_quota>0 "
                        + "ORDER BY calc_time DESC LIMIT 1", BigDecimal.class, orgId);
        if (!own.isEmpty() && own.get(0) != null) {
            return own.get(0);
        }
        List<BigDecimal> peers = jdbc.queryForList(
                "SELECT AVG(p.base_quota) FROM fin_credit_profile p "
                        + "JOIN sys_org o ON o.id=p.org_id AND o.deleted=0 "
                        + "WHERE p.base_quota>0 AND o.industry_type IS NOT NULL "
                        + "AND o.industry_type=(SELECT industry_type FROM sys_org WHERE id=? AND deleted=0)",
                BigDecimal.class, orgId);
        if (!peers.isEmpty() && peers.get(0) != null) {
            return peers.get(0);
        }
        throw new BizException("该企业尚未配置授信基准额度，暂无法生成预授信，请联系平台管理员");
    }

    private boolean isClosed(String status) {
        return "CLOSED".equalsIgnoreCase(status) || "已闭环".equals(status);
    }

    private void saveProfile(Long orgId, int s, String level, Map<String, Object> detail,
                             BigDecimal baseQuota, BigDecimal creditQuota, int history, int applies) {
        try {
            FinCreditProfile p = profileMapper.selectOne(new LambdaQueryWrapper<FinCreditProfile>()
                    .eq(FinCreditProfile::getOrgId, orgId).last("limit 1"));
            boolean insert = p == null;
            if (insert) {
                p = new FinCreditProfile();
                p.setOrgId(orgId);
                p.setCreateTime(LocalDateTime.now());
            }
            p.setScore(BigDecimal.valueOf(s));
            p.setLevel(level);
            p.setScoreDetailJson(objectMapper.writeValueAsString(detail));
            p.setBaseQuota(baseQuota);
            p.setCreditQuota(creditQuota);
            p.setHistoryCount(history);
            p.setApplyCount(applies);
            p.setCalcTime(LocalDateTime.now());
            p.setUpdateTime(LocalDateTime.now());
            if (insert) {
                profileMapper.insert(p);
            } else {
                profileMapper.updateById(p);
            }
        } catch (Exception e) {
            log.warn("信誉档案回写失败：{}", e.getMessage());
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}