package com.qnct.service;

import com.qnct.security.DataScopeContext;
import com.qnct.security.LoginUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 助手数据库实况快照：按角色与数据范围组装企业/省厅/机构/国家/超管上下文。
 * 从 AiAssistantService 拆出，便于独立测试与维护。
 */
@Slf4j
@Service
public class AiContextService {

    private final JdbcTemplate jdbc;

    public AiContextService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

/* ---------------- 数据库实况（按角色 + 数据范围） ---------------- */
    public String snapshot(LoginUser user, String locale) {
        StringBuilder sb = new StringBuilder();
        boolean en = "en".equalsIgnoreCase(locale);
        try {
            switch (user.getRoleKey() == null ? "" : user.getRoleKey()) {
                case "enterprise" -> enterpriseSnapshot(user.getOrgId(), sb, en);
                case "gov" -> govSnapshot(sb, en);
                case "agency" -> agencySnapshot(sb, en);
                case "national" -> nationalSnapshot(sb, en);
                case "admin" -> adminSnapshot(sb, en);
                default -> { }
            }
        } catch (Exception e) {
            log.debug("AI 数据库上下文组装失败：{}", e.getMessage());
        }
        return sb.toString();
    }

    private void enterpriseSnapshot(Long orgId, StringBuilder sb, boolean en) {
        if (orgId == null) return;
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT period, scope, SUM(emission_co2e) AS total FROM ent_activity_data " +
                            "WHERE org_id = ? GROUP BY period, scope ORDER BY period DESC LIMIT 30", orgId);
            if (!rows.isEmpty()) {
                Map<String, BigDecimal> sum = new LinkedHashMap<>();
                for (Map<String, Object> r : rows) {
                    if (r.get("period") == null || r.get("total") == null) continue;
                    sum.merge(String.valueOf(r.get("period")), toDecimal(r.get("total")), BigDecimal::add);
                }
                sb.append(en ? "Recent emissions (tCO2e): " : "近期排放(tCO2e)：");
                int n = 0;
                for (Map.Entry<String, BigDecimal> e : sum.entrySet()) {
                    if (n++ >= 6) break;
                    sb.append(e.getKey()).append('=')
                            .append(e.getValue().divide(BigDecimal.valueOf(1000), 1, RoundingMode.HALF_UP))
                            .append(en ? "; " : "；");
                }
                String latest = String.valueOf(rows.get(0).get("period"));
                // 英文模式只给汇总：活动名是业务中文数据，拼接会造成中英混排
                if (!en) {
                    List<Map<String, Object>> acts = jdbc.queryForList(
                            "SELECT activity_name, quantity, unit, emission_co2e FROM ent_activity_data " +
                                    "WHERE org_id = ? AND period = ? ORDER BY emission_co2e DESC LIMIT 5", orgId, latest);
                    if (!acts.isEmpty()) {
                        sb.append("最新期 ").append(latest).append(" 主要活动：");
                        for (Map<String, Object> a : acts) {
                            sb.append(a.get("activity_name")).append(' ').append(a.get("quantity"))
                                    .append(a.get("unit")).append("（")
                                    .append(toDecimal(a.get("emission_co2e")).divide(BigDecimal.valueOf(1000), 1, RoundingMode.HALF_UP))
                                    .append("t）").append('；');
                        }
                    }
                }
            } else {
                sb.append(en ? "No activity data yet." : "该企业暂无活动数据。");
            }
        } catch (Exception e) {
            log.debug("企业排放上下文失败：{}", e.getMessage());
        }
        try {
            if (en) {
                sb.append("Valid passports: ").append(count(
                        "SELECT COUNT(*) FROM carbon_passport WHERE org_id = ? AND status = 'VALID'", orgId)).append("; ");
                sb.append("Pending alerts: ").append(count(
                        "SELECT COUNT(*) FROM gov_anomaly_alert WHERE org_id = ? AND status = 'PENDING'", orgId)).append("; ");
                sb.append("Evidence records: ").append(count(
                        "SELECT COUNT(*) FROM ent_evidence_chain WHERE org_id = ? AND deleted = 0", orgId)).append("; ");
                sb.append("Export packages: ").append(count(
                        "SELECT COUNT(*) FROM data_package WHERE org_id = ? AND deleted = 0", orgId)).append('.');
            } else {
                sb.append("有效护照 ").append(count(
                        "SELECT COUNT(*) FROM carbon_passport WHERE org_id = ? AND status = 'VALID'", orgId)).append(" 张；");
                sb.append("待处理预警 ").append(count(
                        "SELECT COUNT(*) FROM gov_anomaly_alert WHERE org_id = ? AND status = 'PENDING'", orgId)).append(" 条；");
                sb.append("证据链记录 ").append(count(
                        "SELECT COUNT(*) FROM ent_evidence_chain WHERE org_id = ? AND deleted = 0", orgId)).append(" 条；");
                sb.append("出海数据包 ").append(count(
                        "SELECT COUNT(*) FROM data_package WHERE org_id = ? AND deleted = 0", orgId)).append(" 个。");
            }
        } catch (Exception e) {
            log.debug("企业统计上下文失败：{}", e.getMessage());
        }
    }

    private void govSnapshot(StringBuilder sb, boolean en) {
        try {
            String city = DataScopeContext.regionCity();
            boolean scoped = city != null && !city.isBlank();
            String area = en ? (scoped ? "This city: " : "Province-wide: ") : (scoped ? "本市州" : "全省");
            String citySql = scoped ? " AND o.city = ?" : "";
            Object[] cityArg = scoped ? new Object[]{city} : new Object[]{};
            if (en) {
                sb.append(area).append("pending anomaly alerts ").append(count(
                        "SELECT COUNT(*) FROM gov_anomaly_alert a JOIN sys_org o ON o.id = a.org_id AND o.deleted = 0 "
                                + "WHERE a.status = 'PENDING'" + citySql, cityArg)).append("; ");
                sb.append(area).append("reviews pending ").append(count(
                        "SELECT COUNT(*) FROM gov_review_task t JOIN sys_org o ON o.id = t.source_org_id AND o.deleted = 0 "
                                + "WHERE t.status = 'PENDING'" + citySql, cityArg)).append("; ");
                sb.append(area).append("inspection tasks pending/in progress ").append(count(
                        "SELECT COUNT(*) FROM gov_inspection_task t JOIN sys_org o ON o.id = t.org_id AND o.deleted = 0 "
                                + "WHERE t.status IN ('PENDING','DOING') AND t.deleted = 0" + citySql, cityArg)).append("; ");
                sb.append(area).append("provincial registration applications ").append(scoped
                        ? count("SELECT COUNT(*) FROM sys_register_apply WHERE status = 'PENDING_PROVINCE' AND city = ?", city)
                        : count("SELECT COUNT(*) FROM sys_register_apply WHERE status = 'PENDING_PROVINCE'")).append("; ");
                sb.append(area).append("valid passports ").append(count(
                        "SELECT COUNT(*) FROM carbon_passport p JOIN sys_org o ON o.id = p.org_id AND o.deleted = 0 "
                                + "WHERE p.status = 'VALID'" + citySql, cityArg)).append('.');
            } else {
                sb.append(area).append("待处理异常预警 ").append(count(
                        "SELECT COUNT(*) FROM gov_anomaly_alert a JOIN sys_org o ON o.id = a.org_id AND o.deleted = 0 "
                                + "WHERE a.status = 'PENDING'" + citySql, cityArg)).append(" 条；");
                sb.append(area).append("待初审任务 ").append(count(
                        "SELECT COUNT(*) FROM gov_review_task t JOIN sys_org o ON o.id = t.source_org_id AND o.deleted = 0 "
                                + "WHERE t.status = 'PENDING'" + citySql, cityArg)).append(" 条；");
                sb.append(area).append("待核查/进行中执法任务 ").append(count(
                        "SELECT COUNT(*) FROM gov_inspection_task t JOIN sys_org o ON o.id = t.org_id AND o.deleted = 0 "
                                + "WHERE t.status IN ('PENDING','DOING') AND t.deleted = 0" + citySql, cityArg)).append(" 个；");
                sb.append(area).append("待省级注册初审 ").append(scoped
                        ? count("SELECT COUNT(*) FROM sys_register_apply WHERE status = 'PENDING_PROVINCE' AND city = ?", city)
                        : count("SELECT COUNT(*) FROM sys_register_apply WHERE status = 'PENDING_PROVINCE'")).append(" 件；");
                sb.append(area).append("有效护照 ").append(count(
                        "SELECT COUNT(*) FROM carbon_passport p JOIN sys_org o ON o.id = p.org_id AND o.deleted = 0 "
                                + "WHERE p.status = 'VALID'" + citySql, cityArg)).append(" 张。");
            }
        } catch (Exception e) {
            log.debug("省厅统计上下文失败：{}", e.getMessage());
        }
    }

    private void agencySnapshot(StringBuilder sb, boolean en) {
        try {
            if (en) {
                sb.append("Reviews pending/in progress: ").append(count(
                        "SELECT COUNT(*) FROM agency_review WHERE status IN ('PENDING','REVIEWING')")).append("; ");
                sb.append("Data packages submitted/reviewing: ").append(count(
                        "SELECT COUNT(*) FROM data_package WHERE status IN ('SUBMITTED','REVIEWING') AND deleted = 0")).append("; ");
                sb.append("Reviews completed: ").append(count(
                        "SELECT COUNT(*) FROM agency_review WHERE status = 'DONE'")).append('.');
            } else {
                sb.append("待复核/复核中任务 ").append(count(
                        "SELECT COUNT(*) FROM agency_review WHERE status IN ('PENDING','REVIEWING')")).append(" 个；");
                sb.append("已提交/核查中数据包 ").append(count(
                        "SELECT COUNT(*) FROM data_package WHERE status IN ('SUBMITTED','REVIEWING') AND deleted = 0")).append(" 个；");
                sb.append("已完成复核 ").append(count(
                        "SELECT COUNT(*) FROM agency_review WHERE status = 'DONE'")).append(" 个。");
            }
        } catch (Exception e) {
            log.debug("核查机构统计上下文失败：{}", e.getMessage());
        }
    }

    private void nationalSnapshot(StringBuilder sb, boolean en) {
        try {
            if (en) {
                sb.append("National registration final reviews pending: ").append(count(
                        "SELECT COUNT(*) FROM sys_register_apply WHERE status = 'PENDING_NATIONAL'")).append("; ");
                sb.append("Registrations approved: ").append(count(
                        "SELECT COUNT(*) FROM sys_register_apply WHERE status = 'APPROVED'")).append("; ");
                sb.append("Valid passports nationwide: ").append(count(
                        "SELECT COUNT(*) FROM carbon_passport WHERE status = 'VALID'")).append('.');
            } else {
                sb.append("待国家注册终审 ").append(count(
                        "SELECT COUNT(*) FROM sys_register_apply WHERE status = 'PENDING_NATIONAL'")).append(" 件；");
                sb.append("累计注册通过 ").append(count(
                        "SELECT COUNT(*) FROM sys_register_apply WHERE status = 'APPROVED'")).append(" 件；");
                sb.append("全国有效护照 ").append(count(
                        "SELECT COUNT(*) FROM carbon_passport WHERE status = 'VALID'")).append(" 张。");
            }
        } catch (Exception e) {
            log.debug("国家级统计上下文失败：{}", e.getMessage());
        }
    }

    private void adminSnapshot(StringBuilder sb, boolean en) {
        try {
            if (en) {
                sb.append("System users: ").append(count("SELECT COUNT(*) FROM sys_user")).append("; ");
                sb.append("Organizations: ").append(count("SELECT COUNT(*) FROM sys_org")).append("; ");
                sb.append("Hash chain blocks: ").append(count("SELECT COUNT(*) FROM sys_hash_chain")).append("; ");
                sb.append("API calls today: ").append(count(
                        "SELECT COUNT(*) FROM sys_api_invoke_log WHERE create_time >= CURDATE()")).append('.');
            } else {
                sb.append("系统用户 ").append(count("SELECT COUNT(*) FROM sys_user")).append(" 个；");
                sb.append("接入机构 ").append(count("SELECT COUNT(*) FROM sys_org")).append(" 家；");
                sb.append("哈希链区块 ").append(count("SELECT COUNT(*) FROM sys_hash_chain")).append(" 个；");
                sb.append("今日接口调用 ").append(count(
                        "SELECT COUNT(*) FROM sys_api_invoke_log WHERE create_time >= CURDATE()")).append(" 次。");
            }
        } catch (Exception e) {
            log.debug("超管统计上下文失败：{}", e.getMessage());
        }
    }

    private long count(String sql, Object... args) {
        try {
            Long v = jdbc.queryForObject(sql, Long.class, args);
            return v == null ? 0 : v;
        } catch (Exception e) {
            return 0;
        }
    }

    private static BigDecimal toDecimal(Object v) {
        if (v == null) return BigDecimal.ZERO;
        try {
            return new BigDecimal(String.valueOf(v));
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }
}
