package com.qnct.controller.admin;

import com.qnct.common.BizException;
import com.qnct.common.PageQuery;
import com.qnct.common.Result;
import com.qnct.event.BizNotificationEvent;
import com.qnct.security.SecurityUtils;
import com.qnct.service.HashChainService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 管理端 · 绿色金融授信审批：SUBMITTED/APPROVING → APPROVED（批复额度并回写信誉档案）或 REJECTED。
 * 审批结果写入哈希链，企业端可在「绿色金融」查看批复状态。
 */
@RestController
@RequestMapping("/api/v1/admin/finance")
public class AdminFinanceController {

    private final JdbcTemplate jdbc;
    private final HashChainService hashChain;
    private final ApplicationEventPublisher events;

    public AdminFinanceController(JdbcTemplate jdbc, HashChainService hashChain,
                                  ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.hashChain = hashChain;
        this.events = events;
    }

    @GetMapping("/applications")
    public Result<List<Map<String, Object>>> applications(@RequestParam(required = false) String status,
                                                         @RequestParam(required = false) Integer page,
                                                         @RequestParam(required = false) Integer size) {
        StringBuilder where = new StringBuilder(" WHERE a.deleted=0");
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            where.append(" AND a.status=?");
            args.add(status);
        }
        String select = "SELECT a.id, a.apply_no, a.org_id, o.name AS org_name, o.city, a.bank_name, "
                + "a.apply_quota, a.approved_quota, a.purpose, a.status, a.review_comment, "
                + "a.review_time, a.create_time "
                + "FROM fin_credit_apply a JOIN sys_org o ON o.id=a.org_id AND o.deleted=0 ";
        String order = " ORDER BY a.id DESC";
        if (!PageQuery.requested(page, size)) {
            return Result.ok(jdbc.queryForList(select + where + order + " LIMIT 100", args.toArray()));
        }
        PageQuery pq = PageQuery.of(page, size);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_credit_apply a "
                + "JOIN sys_org o ON o.id=a.org_id AND o.deleted=0" + where, Long.class, args.toArray());
        List<Object> dataArgs = new ArrayList<>(args);
        dataArgs.add(pq.size());
        dataArgs.add(pq.offset());
        return Result.okPage(jdbc.queryForList(select + where + order + " LIMIT ? OFFSET ?",
                dataArgs.toArray()), total == null ? 0 : total);
    }

    /** 审批通过：记录批复额度并回写 fin_credit_profile.credit_quota，结果上链 */
    @PostMapping("/applications/{id}/approve")
    @Transactional
    public Result<Map<String, Object>> approve(@PathVariable Long id,
                                               @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> row = lockApply(id);
        if (row == null) return Result.fail(404, "授信申请不存在");
        String status = String.valueOf(row.get("status"));
        if ("APPROVED".equals(status)) {
            Map<String, Object> already = new LinkedHashMap<>();
            already.put("approved", true);
            already.put("id", id);
            already.put("status", "APPROVED");
            already.put("already", true);
            already.put("approvedQuota", row.get("approved_quota"));
            return Result.ok(already);
        }
        if (!"SUBMITTED".equals(status) && !"APPROVING".equals(status)) {
            return Result.fail(409, "当前状态 " + status + " 不允许审批通过");
        }
        BigDecimal approvedQuota = decimal(body == null ? null : body.get("approvedQuota"),
                (BigDecimal) row.get("apply_quota"));
        if (approvedQuota == null || approvedQuota.compareTo(BigDecimal.ZERO) <= 0) {
            return Result.fail(400, "批复额度 approvedQuota 必须大于 0");
        }
        String comment = body == null || body.get("comment") == null ? "授信审批通过" : body.get("comment").toString();
        Long orgId = ((Number) row.get("org_id")).longValue();
        Long userId = SecurityUtils.userId();

        int updated = jdbc.update(
                "UPDATE fin_credit_apply SET status='APPROVED', approved_quota=?, review_by=?, "
                        + "review_time=NOW(), review_comment=? "
                        + "WHERE id=? AND deleted=0 AND status IN ('SUBMITTED','APPROVING')",
                approvedQuota, userId, comment, id);
        if (updated == 0) return Result.fail(409, "状态已变化，请刷新后重试");

        int profileUpdated = jdbc.update(
                "UPDATE fin_credit_profile SET credit_quota=?, update_time=NOW() WHERE org_id=?",
                approvedQuota, orgId);
        if (profileUpdated == 0) {
            throw new BizException(409, "企业尚无信誉档案，无法回写授信额度");
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("applyNo", row.get("apply_no"));
        payload.put("orgId", orgId);
        payload.put("applyQuota", row.get("apply_quota"));
        payload.put("approvedQuota", approvedQuota);
        payload.put("reviewBy", userId);
        var block = hashChain.append("FINANCE_APPROVE", id,
                String.valueOf(row.get("apply_no")), payload, userId);

        events.publishEvent(new BizNotificationEvent("FINANCE", null, 1L,
                "绿色金融授信审批通过", "申请 " + row.get("apply_no") + " 已批复 "
                        + approvedQuota + " 万元，企业信誉档案额度同步更新。"));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("approved", true);
        out.put("id", id);
        out.put("status", "APPROVED");
        out.put("approvedQuota", approvedQuota);
        out.put("blockSeq", block.getBlockSeq());
        out.put("chainHash", block.getDataHash());
        return Result.ok(out);
    }

    /** 审批驳回：记录原因，不改变信誉档案额度 */
    @PostMapping("/applications/{id}/reject")
    @Transactional
    public Result<Map<String, Object>> reject(@PathVariable Long id,
                                              @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> row = lockApply(id);
        if (row == null) return Result.fail(404, "授信申请不存在");
        String status = String.valueOf(row.get("status"));
        if ("REJECTED".equals(status)) {
            return Result.ok(Map.of("rejected", true, "id", id, "status", "REJECTED", "already", true));
        }
        if (!"SUBMITTED".equals(status) && !"APPROVING".equals(status)) {
            return Result.fail(409, "当前状态 " + status + " 不允许驳回");
        }
        String comment = body == null || body.get("comment") == null || body.get("comment").toString().isBlank()
                ? "授信审批未通过" : body.get("comment").toString().trim();
        Long userId = SecurityUtils.userId();
        int updated = jdbc.update(
                "UPDATE fin_credit_apply SET status='REJECTED', review_by=?, review_time=NOW(), "
                        + "review_comment=? WHERE id=? AND deleted=0 AND status IN ('SUBMITTED','APPROVING')",
                userId, comment, id);
        if (updated == 0) return Result.fail(409, "状态已变化，请刷新后重试");
        hashChain.append("FINANCE_REJECT", id, String.valueOf(row.get("apply_no")),
                Map.of("applyNo", row.get("apply_no"), "reviewBy", userId, "comment", comment), userId);
        return Result.ok(Map.of("rejected", true, "id", id, "status", "REJECTED", "reason", comment));
    }

    private Map<String, Object> lockApply(Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT a.*, o.name AS org_name FROM fin_credit_apply a "
                        + "JOIN sys_org o ON o.id=a.org_id AND o.deleted=0 "
                        + "WHERE a.id=? AND a.deleted=0 FOR UPDATE", id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private BigDecimal decimal(Object raw, BigDecimal fallback) {
        if (raw == null || raw.toString().isBlank()) return fallback;
        try {
            return new BigDecimal(raw.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
