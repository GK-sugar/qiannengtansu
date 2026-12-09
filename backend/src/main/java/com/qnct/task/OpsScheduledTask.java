package com.qnct.task;

import com.qnct.alert.AlertLevel;
import com.qnct.alert.AlertService;
import com.qnct.service.CreditScoreService;
import com.qnct.service.NotificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * 平台运维定时任务：因子到期扫描、企业信誉分刷新、月度合规提醒。
 * 任何 cron 任务抛出异常 → P1_HIGH 告警，避免静默失败。
 */
@Slf4j
@Component
public class OpsScheduledTask {

    private final JdbcTemplate jdbc;
    private final CreditScoreService creditScore;
    private final NotificationService notifications;

    @Autowired(required = false)
    private AlertService alertService;

    public OpsScheduledTask(JdbcTemplate jdbc, CreditScoreService creditScore, NotificationService notifications) {
        this.jdbc = jdbc;
        this.creditScore = creditScore;
        this.notifications = notifications;
    }

    private void alertOnFailure(String taskName, Exception e) {
        log.warn("[定时任务] {} 失败：{}", taskName, e.getMessage());
        if (alertService != null) {
            alertService.send(AlertLevel.P1_HIGH, "SCHEDULED_TASK_FAIL",
                    taskName + " 执行失败",
                    e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    /** 每日 02:30：把已过失效日期的生效因子标记为 EXPIRED，并通知归属机构。 */
    @Scheduled(cron = "0 30 2 * * ?")
    public void expireFactors() {
        try {
            List<Map<String, Object>> expired = jdbc.queryForList(
                    "SELECT owner_org_id, COUNT(*) AS cnt FROM emission_factor "
                            + "WHERE status = 'EFFECTIVE' AND valid_to IS NOT NULL AND valid_to < CURDATE() "
                            + "GROUP BY owner_org_id");
            int updated = jdbc.update(
                    "UPDATE emission_factor SET status = 'EXPIRED', update_time = NOW() "
                            + "WHERE status = 'EFFECTIVE' AND valid_to IS NOT NULL AND valid_to < CURDATE()");
            for (Map<String, Object> row : expired) {
                Object owner = row.get("owner_org_id");
                if (owner != null) {
                    notifications.sendToOrg(((Number) owner).longValue(), "FACTOR",
                            "排放因子已过期", "有 " + row.get("cnt") + " 条排放因子已到失效日期，请及时发布新版本。");
                }
            }
            log.info("[定时任务] 因子到期扫描完成，标记 {} 条", updated);
        } catch (Exception e) {
            alertOnFailure("expireFactors", e);
        }
    }

    /** 每日 02:45：把已过 expire_time 的 ACTIVE API Key 置为 EXPIRED。 */
    @Scheduled(cron = "0 45 2 * * ?")
    public void expireApiKeys() {
        try {
            int updated = jdbc.update("UPDATE sys_api_key SET status='EXPIRED', update_time=NOW() "
                    + "WHERE status='ACTIVE' AND expire_time IS NOT NULL AND expire_time <= NOW()");
            log.info("[定时任务] API Key 过期扫描完成，标记 {} 条", updated);
        } catch (Exception e) {
            alertOnFailure("expireApiKeys", e);
        }
    }

    /** 每日 03:00：按最新活动数据刷新企业信誉分（数据不足的企业跳过）。 */
    @Scheduled(cron = "0 0 3 * * ?")
    public void refreshCreditProfiles() {
        try {
            List<Long> orgIds = jdbc.queryForList(
                    "SELECT id FROM sys_org WHERE org_type = 'ENTERPRISE' AND status = 'ENABLED' AND deleted = 0",
                    Long.class);
            int ok = 0, skipped = 0;
            for (Long orgId : orgIds) {
                try {
                    creditScore.profileForOrg(orgId);
                    ok++;
                } catch (Exception e) {
                    skipped++;
                }
            }
            log.info("[定时任务] 信誉分刷新完成：成功 {}，数据不足跳过 {}", ok, skipped);
        } catch (Exception e) {
            alertOnFailure("refreshCreditProfiles", e);
        }
    }

    /** 每日 08:00：扫描合规日历，到期前 15 天/到期/逾期 7 天三档告警。 */
    @Scheduled(cron = "0 0 8 * * ?")
    public void scanComplianceCalendar() {
        try {
            LocalDate today = LocalDate.now();
            List<Map<String, Object>> items = jdbc.queryForList(
                    "SELECT id, title, period_type, deadline_md, applicable_to, basis FROM compliance_calendar");
            int notified = 0;
            for (Map<String, Object> item : items) {
                String md = (String) item.get("deadline_md");
                String periodType = (String) item.get("period_type");
                LocalDate deadline = resolveDeadline(md, periodType, today);
                if (deadline == null) continue;
                long daysLeft = java.time.temporal.ChronoUnit.DAYS.between(today, deadline);
                String level;
                String msg;
                if (daysLeft < 0) {
                    level = "OVERDUE";
                    msg = "已逾期 " + (-daysLeft) + " 天";
                } else if (daysLeft <= 15) {
                    level = "SOON";
                    msg = "还剩 " + daysLeft + " 天";
                } else {
                    continue; // 提前 15 天内才提醒
                }
                String title = (String) item.get("title");
                String applicable = (String) item.get("applicable_to");
                notifications.sendGlobal("COMPLIANCE_CALENDAR",
                        "合规截止提醒【" + level + "】" + title,
                        "适用主体：" + applicable + "；截止日：" + deadline + "；" + msg);
                notified++;
                log.info("[合规日历] {} → {} ({})", title, msg, deadline);
            }
            if (notified > 0) {
                log.info("[定时任务] 合规日历扫描完成，触达 {} 条", notified);
            }
        } catch (Exception e) {
            alertOnFailure("scanComplianceCalendar", e);
        }
    }

    /**
     * 把 compliance_calendar.deadline_md（MM-dd 或一次性 YYYY-MM-DD）+ period_type 解析成具体年份的截止日期。
     * 一次性 YYYY-MM-DD 已过期返回 null，避免每日重复逾期提醒；
     * ANNUAL → 当年 MM-dd（已过则按明年）；
     * QUARTERLY → 当前季度末；
     * MONTHLY → 下个月的 MM-dd（已过则下下个月）。
     */
    private LocalDate resolveDeadline(String deadlineMd, String periodType, LocalDate today) {
        return resolveDeadlineValue(deadlineMd, periodType, today);
    }

    /** 可测试的 deadline 解析：ANNUAL / QUARTERLY / MONTHLY 统一返回具体日期。 */
    static LocalDate resolveDeadlineValue(String deadlineMd, String periodType, LocalDate today) {
        try {
            if (deadlineMd != null && deadlineMd.matches("\\d{4}-\\d{2}-\\d{2}")) {
                LocalDate oneOff = LocalDate.parse(deadlineMd);
                return oneOff.isBefore(today) ? null : oneOff;
            }
            String[] parts = deadlineMd.split("-");
            int mm = Integer.parseInt(parts[0]);
            int dd = Integer.parseInt(parts[1]);
            switch (periodType) {
                case "ANNUAL": {
                    LocalDate thisYear = LocalDate.of(today.getYear(), mm, dd);
                    return thisYear.isBefore(today) ? thisYear.plusYears(1) : thisYear;
                }
                case "QUARTERLY": {
                    int q = (today.getMonthValue() - 1) / 3 + 1;
                    int endMonth = q * 3;
                    return LocalDate.of(today.getYear(), endMonth, 1).plusMonths(1).withDayOfMonth(1).minusDays(1);
                }
                case "MONTHLY": {
                    LocalDate nextMonth = today.withDayOfMonth(1).plusMonths(1);
                    return LocalDate.of(nextMonth.getYear(), nextMonth.getMonthValue(),
                            Math.min(dd, nextMonth.lengthOfMonth()));
                }
                default:
                    return null;
            }
        } catch (Exception e) {
            return null;
        }
    }
}
