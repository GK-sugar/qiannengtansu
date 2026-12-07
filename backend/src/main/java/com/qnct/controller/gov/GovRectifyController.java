package com.qnct.controller.gov;

import com.qnct.common.PageQuery;
import com.qnct.common.Result;
import com.qnct.event.BizNotificationEvent;
import com.qnct.security.DataScopeContext;
import com.qnct.security.SecurityUtils;
import com.qnct.service.HashChainService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 省厅端 · 整改闭环：查看企业整改事项并确认闭环（企业提交 → 监管确认 → 已闭环）。
 */
@RestController
@RequestMapping("/api/v1/gov/rectify")
public class GovRectifyController {

    private final JdbcTemplate jdbc;
    private final HashChainService hashChain;
    private final ApplicationEventPublisher events;

    public GovRectifyController(JdbcTemplate jdbc, HashChainService hashChain,
                                ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.hashChain = hashChain;
        this.events = events;
    }

    @GetMapping("/issues")
    public Result<List<Map<String, Object>>> issues(@RequestParam(required = false) String status,
                                                    @RequestParam(required = false) Integer page,
                                                    @RequestParam(required = false) Integer size) {
        if (DataScopeContext.isSelfScope()) {
            return Result.ok(List.of());
        }
        String city = DataScopeContext.regionCity();
        StringBuilder where = new StringBuilder(" WHERE i.deleted=0");
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            if ("RECTIFYING".equals(status) || "整改中".equals(status)) {
                where.append(" AND i.status IN ('RECTIFYING','整改中')");
            } else if ("CLOSED".equals(status) || "已闭环".equals(status)) {
                where.append(" AND i.status IN ('CLOSED','已闭环')");
            } else if ("PENDING".equals(status) || "待整改".equals(status)) {
                where.append(" AND i.status IN ('PENDING','待整改')");
            } else {
                where.append(" AND i.status=?");
                args.add(status);
            }
        }
        if (city != null) {
            where.append(" AND o.city=?");
            args.add(city);
        }
        String select = "SELECT i.id, i.issue_no, i.org_id, o.name AS org_name, o.city, i.source_type, "
                + "i.topic, i.risk_level, i.status, i.submit_time, i.close_time, i.close_comment, i.hash_chain_seq "
                + "FROM ent_rectify_issue i JOIN sys_org o ON o.id=i.org_id AND o.deleted=0 ";
        String order = " ORDER BY i.update_time DESC, i.id DESC";
        if (!PageQuery.requested(page, size)) {
            return Result.ok(jdbc.queryForList(select + where + order + " LIMIT 100", args.toArray()));
        }
        PageQuery pq = PageQuery.of(page, size);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM ent_rectify_issue i "
                + "JOIN sys_org o ON o.id=i.org_id AND o.deleted=0" + where, Long.class, args.toArray());
        List<Object> dataArgs = new ArrayList<>(args);
        dataArgs.add(pq.size());
        dataArgs.add(pq.offset());
        return Result.okPage(jdbc.queryForList(select + where + order + " LIMIT ? OFFSET ?",
                dataArgs.toArray()), total == null ? 0 : total);
    }

    /** 确认闭环：整改中 → 已闭环，记录意见并上链；重复提交幂等 */
    @PostMapping("/{issueNo}/close")
    @Transactional
    public Result<Map<String, Object>> close(@PathVariable String issueNo,
                                             @RequestBody(required = false) Map<String, Object> body) {
        if (DataScopeContext.isSelfScope()) {
            return Result.fail(403, "SELF 执法员账号无整改闭环权限");
        }
        String city = DataScopeContext.regionCity();
        String sql = "SELECT i.id, i.org_id, i.status FROM ent_rectify_issue i "
                + "JOIN sys_org o ON o.id=i.org_id AND o.deleted=0 "
                + "WHERE i.issue_no=? AND i.deleted=0" + (city == null ? "" : " AND o.city=?")
                + " FOR UPDATE";
        List<Map<String, Object>> rows = city == null
                ? jdbc.queryForList(sql, issueNo)
                : jdbc.queryForList(sql, issueNo, city);
        if (rows.isEmpty()) {
            return Result.fail(404, "整改事项不存在或无权操作");
        }
        Map<String, Object> row = rows.get(0);
        String status = String.valueOf(row.get("status"));
        if ("CLOSED".equals(status) || "已闭环".equals(status)) {
            Map<String, Object> already = new LinkedHashMap<>();
            already.put("closed", true);
            already.put("issueNo", issueNo);
            already.put("already", true);
            return Result.ok(already);
        }
        if (!"整改中".equals(status) && !"RECTIFYING".equals(status)) {
            return Result.fail(409, "当前状态 " + status + " 不允许闭环（仅整改中可确认闭环）");
        }
        String comment = body == null || body.get("comment") == null || body.get("comment").toString().isBlank()
                ? "整改材料齐全，确认闭环" : body.get("comment").toString().trim();
        Long userId = SecurityUtils.userId();
        Long orgId = ((Number) row.get("org_id")).longValue();
        Long id = ((Number) row.get("id")).longValue();
        int updated = jdbc.update(
                "UPDATE ent_rectify_issue SET status='CLOSED', close_by=?, close_time=NOW(), "
                        + "close_comment=? WHERE id=? AND deleted=0 AND status IN ('整改中','RECTIFYING')",
                userId, comment, id);
        if (updated == 0) {
            return Result.fail(409, "状态已变化，请刷新后重试");
        }
        var block = hashChain.append("RECTIFY_CLOSE", id, issueNo,
                Map.of("issueNo", issueNo, "orgId", orgId, "status", "CLOSED",
                        "comment", comment, "closeBy", userId), userId);
        events.publishEvent(new BizNotificationEvent("RECTIFY", null, 1L,
                "整改事项已闭环", "企业 " + orgId + " 的整改事项 " + issueNo
                        + " 已由省厅确认闭环（区块 #" + block.getBlockSeq() + "）。"));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("closed", true);
        out.put("issueNo", issueNo);
        out.put("status", "CLOSED");
        out.put("blockSeq", block.getBlockSeq());
        out.put("chainHash", block.getDataHash());
        return Result.ok(out);
    }
}
