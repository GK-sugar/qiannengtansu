package com.qnct.controller.gov;

import com.qnct.common.BizException;
import com.qnct.common.PageQuery;
import com.qnct.common.Result;
import com.qnct.security.DataScopeContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 省厅端 · 核查工作台（G8.1）
 * 抽样计划 → 核查发现 → 整改（CAP）→ 核查声明，全流程挂在工作台任务下；
 * 任务来源复用 gov_inspection_task，发现项落 gov_verification_finding。
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/gov/verification")
public class GovVerificationController {

    private final JdbcTemplate jdbc;

    public GovVerificationController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 核查任务列表（含发现项数量）；传 page/size 时分页返回 total */
    @GetMapping("/tasks")
    public Result<List<Map<String, Object>>> tasks(@RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer size) {
        try {
            String city = DataScopeContext.regionCity();
            String select = "SELECT t.id, t.task_no, t.title, t.org_id, t.type, t.status, t.plan_start, t.plan_end, t.address, t.`desc`, "
                    + "(SELECT COUNT(*) FROM gov_verification_finding f WHERE f.task_id=t.id AND f.deleted=0) AS finding_count, "
                    + "(SELECT COUNT(*) FROM gov_verification_finding f WHERE f.task_id=t.id AND f.deleted=0 AND f.status='OPEN') AS open_count ";
            String from = "FROM gov_inspection_task t JOIN sys_org o ON o.id=t.org_id AND o.deleted=0 "
                    + "WHERE t.deleted=0" + (city == null ? "" : " AND o.city=?");
            Object[] scopeArgs = city == null ? new Object[]{} : new Object[]{city};
            if (!PageQuery.requested(page, size)) {
                String sql = select + from + " ORDER BY t.id DESC LIMIT 50";
                return Result.ok(jdbc.queryForList(sql, scopeArgs));
            }
            PageQuery pq = PageQuery.of(page, size);
            Long total = jdbc.queryForObject("SELECT COUNT(*) " + from, Long.class, scopeArgs);
            Object[] dataArgs = city == null
                    ? new Object[]{pq.size(), pq.offset()}
                    : new Object[]{city, pq.size(), pq.offset()};
            String sql = select + from + " ORDER BY t.id DESC LIMIT ? OFFSET ?";
            return Result.okPage(jdbc.queryForList(sql, dataArgs), total == null ? 0 : total);
        } catch (Exception e) {
            return Result.ok(List.of());
        }
    }

    /** 工作台概览：任务状态、发现项闭环情况 */
    @GetMapping("/summary")
    public Result<Map<String, Object>> summary() {
        Map<String, Object> m = new LinkedHashMap<>();
        String city = DataScopeContext.regionCity();
        try {
            String taskSql = "SELECT COUNT(*) task_total, SUM(t.status='DONE') task_done, "
                    + "SUM(t.status='DOING') task_doing, SUM(t.status='PENDING') task_pending "
                    + "FROM gov_inspection_task t JOIN sys_org o ON o.id=t.org_id AND o.deleted=0 "
                    + "WHERE t.deleted=0" + (city == null ? "" : " AND o.city=?");
            Map<String, Object> t = city == null ? jdbc.queryForMap(taskSql) : jdbc.queryForMap(taskSql, city);
            m.putAll(t);
            // org_id 在 V31 统一回填，任务类与 EPD（task_id 为 NULL）发现项都能按市州过滤
            String findingScope = city == null ? "" : " AND f.org_id IN (SELECT id FROM sys_org WHERE deleted=0 AND city=?)";
            String findingSql = "SELECT COUNT(*) finding_total, SUM(f.status='OPEN') open_count, "
                    + "SUM(f.status='CLOSED') closed_count FROM gov_verification_finding f "
                    + "WHERE f.deleted=0" + findingScope;
            Map<String, Object> f = city == null ? jdbc.queryForMap(findingSql) : jdbc.queryForMap(findingSql, city);
            m.putAll(f);
        } catch (Exception e) {
            m.put("task_total", 0);
            m.put("open_count", 0);
            m.put("closed_count", 0);
        }
        return Result.ok(m);
    }

    @GetMapping("/findings")
    public Result<List<Map<String, Object>>> findings(@RequestParam(required = false) Long taskId,
                                                      @RequestParam(required = false) String status,
                                                      @RequestParam(required = false) Integer page,
                                                      @RequestParam(required = false) Integer size) {
        try {
            String city = DataScopeContext.regionCity();
            StringBuilder where = new StringBuilder(" WHERE deleted=0");
            List<Object> args = new ArrayList<>();
            if (taskId != null) {
                where.append(" AND task_id=?");
                args.add(taskId);
            }
            if (status != null && !status.isBlank()) {
                where.append(" AND status=?");
                args.add(status);
            }
            if (city != null) {
                where.append(" AND org_id IN (SELECT id FROM sys_org WHERE deleted=0 AND city=?)");
                args.add(city);
            }
            if (!PageQuery.requested(page, size)) {
                String limit = taskId == null ? " LIMIT 100" : "";
                return Result.ok(jdbc.queryForList(
                        "SELECT * FROM gov_verification_finding" + where + " ORDER BY id DESC" + limit,
                        args.toArray()));
            }
            PageQuery pq = PageQuery.of(page, size);
            Long total = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM gov_verification_finding" + where, Long.class, args.toArray());
            List<Object> dataArgs = new ArrayList<>(args);
            dataArgs.add(pq.size());
            dataArgs.add(pq.offset());
            return Result.okPage(jdbc.queryForList(
                    "SELECT * FROM gov_verification_finding" + where + " ORDER BY id DESC LIMIT ? OFFSET ?",
                    dataArgs.toArray()), total == null ? 0 : total);
        } catch (Exception e) {
            log.warn("[GovVerification] 核查发现项加载失败: {}", e.getMessage(), e);
            throw new BizException(500, "核查发现项加载失败");
        }
    }

    /** 新增抽样计划 / 核查发现 / 整改要求 / 核查声明（市州账号只能给自己市的 task 加发现项） */
    @PostMapping("/findings")
    public Result<Map<String, Object>> addFinding(@RequestBody Map<String, Object> body) {
        String content = body.get("content") == null ? "" : body.get("content").toString().trim();
        if (content.isBlank()) {
            return Result.fail(400, "内容 content 不能为空");
        }
        Long taskId = body.get("taskId") != null ? ((Number) body.get("taskId")).longValue() : null;
        String entName = body.get("entName") == null ? null : body.get("entName").toString().trim();
        // 市州隔离：任务类按任务归属、无任务发现项按企业名定位；两者都写入 org_id 供范围查询
        String city = DataScopeContext.regionCity();
        Long orgId = null;
        if (taskId != null) {
            List<Map<String, Object>> owner = jdbc.queryForList(
                    "SELECT t.org_id, o.city FROM gov_inspection_task t JOIN sys_org o ON o.id=t.org_id AND o.deleted=0 "
                            + "WHERE t.id=? AND t.deleted=0", taskId);
            if (owner.isEmpty() || owner.get(0).get("city") == null) {
                return Result.fail(404, "核查任务不存在");
            }
            if (city != null && !city.equals(String.valueOf(owner.get(0).get("city")))) {
                return Result.fail(403, "无权跨市州操作");
            }
            orgId = ((Number) owner.get(0).get("org_id")).longValue();
        } else if (entName != null && !entName.isBlank()) {
            List<Map<String, Object>> orgs = jdbc.queryForList(
                    "SELECT id, city FROM sys_org WHERE name=? AND deleted=0 ORDER BY id LIMIT 1", entName);
            if (orgs.isEmpty()) {
                return Result.fail(404, "企业不存在：" + entName);
            }
            if (city != null && !city.equals(String.valueOf(orgs.get(0).get("city")))) {
                return Result.fail(403, "无权跨市州操作");
            }
            orgId = ((Number) orgs.get(0).get("id")).longValue();
        }
        String category = body.get("category") == null ? "FINDING" : body.get("category").toString();
        String risk = body.get("risk") == null ? "中" : body.get("risk").toString();
        jdbc.update("INSERT INTO gov_verification_finding (task_id,org_id,task_no,ent_name,category,content,risk,owner,deadline,status) VALUES (?,?,?,?,?,?,?,?,?, 'OPEN')",
                taskId, orgId, body.get("taskNo"), entName, category, content, risk,
                body.get("owner"), body.get("deadline"));
        return Result.ok(Map.of("saved", true, "category", category));
    }

    /** 整改闭环：关闭发现项（市州隔离） */
    @PostMapping("/findings/{id}/close")
    public Result<Map<String, Object>> close(@PathVariable Long id) {
        String city = DataScopeContext.regionCity();
        if (city != null) {
            List<Map<String, Object>> owner = jdbc.queryForList(
                    "SELECT o.city FROM gov_verification_finding f "
                            + "LEFT JOIN gov_inspection_task t ON t.id=f.task_id AND t.deleted=0 "
                            + "LEFT JOIN sys_org o ON o.id=COALESCE(f.org_id,t.org_id) AND o.deleted=0 "
                            + "WHERE f.id=? AND f.deleted=0", id);
            if (owner.isEmpty()) return Result.fail(404, "发现项不存在");
            if (!city.equals(String.valueOf(owner.get(0).get("city")))) {
                return Result.fail(403, "无权跨市州操作");
            }
        }
        int n = jdbc.update("UPDATE gov_verification_finding SET status='CLOSED' WHERE id=? AND deleted=0", id);
        if (n == 0) {
            return Result.fail(404, "发现项不存在");
        }
        return Result.ok(Map.of("closed", true, "id", id));
    }

    // ============================================================================
    // EPD 核查闭环：EPD模板→企业生成→省厅核查→(CAP整改)→EPD签发
    // ============================================================================

    /** 待核查 EPD 声明列表（DECLARED 状态 + 已签发状态回显） */
    @GetMapping("/epd-list")
    public Result<List<Map<String, Object>>> epdList(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        try {
            String city = DataScopeContext.regionCity();
            String select = "SELECT f.id, f.product_name, f.functional_unit, f.period, f.output_qty, "
                    + "f.total_co2e, f.per_unit, f.standard, f.boundary, f.epd_no, f.epd_status, "
                    + "f.org_id, o.name AS org_name, o.city, f.create_time "
                    + "FROM ent_product_footprint f JOIN sys_org o ON o.id=f.org_id AND o.deleted=0 ";
            StringBuilder where = new StringBuilder(
                    " WHERE f.deleted=0 AND f.epd_status != 'DRAFT' AND f.epd_status != 'NONE'");
            List<Object> args = new ArrayList<>();
            if (status != null && !status.isBlank()) {
                where.append(" AND f.epd_status=?");
                args.add(status);
            }
            if (city != null) {
                where.append(" AND o.city=?");
                args.add(city);
            }
            String order = " ORDER BY f.create_time DESC";
            if (!PageQuery.requested(page, size)) {
                String sql = select + where + order + " LIMIT 100";
                return Result.ok(args.isEmpty() ? jdbc.queryForList(sql) : jdbc.queryForList(sql, args.toArray()));
            }
            PageQuery pq = PageQuery.of(page, size);
            Long total = jdbc.queryForObject("SELECT COUNT(*) FROM ent_product_footprint f "
                    + "JOIN sys_org o ON o.id=f.org_id AND o.deleted=0 " + where, Long.class, args.toArray());
            List<Object> dataArgs = new ArrayList<>(args);
            dataArgs.add(pq.size());
            dataArgs.add(pq.offset());
            return Result.okPage(jdbc.queryForList(select + where + order + " LIMIT ? OFFSET ?",
                    dataArgs.toArray()), total == null ? 0 : total);
        } catch (Exception e) {
            log.warn("[GovVerification] EPD 核查列表加载失败: {}", e.getMessage(), e);
            throw new BizException(500, "EPD 核查列表加载失败");
        }
    }

    /** EPD 审核通过 → VERIFIED，可进入签发环节（市州隔离） */
    @PostMapping("/epd-approve")
    @Transactional
    public Result<Map<String, Object>> epdApprove(@RequestBody Map<String, Object> body) {
        Object id = body.get("id");
        if (id == null) return Result.fail(400, "id 不能为空");
        long eid = ((Number) id).longValue();
        String comment = body.get("comment") == null ? null : body.get("comment").toString();
        String city = DataScopeContext.regionCity();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT f.epd_status, o.city FROM ent_product_footprint f JOIN sys_org o ON o.id=f.org_id AND o.deleted=0 "
                        + "WHERE f.id=? AND f.deleted=0", eid);
        if (rows.isEmpty()) return Result.fail(404, "EPD 声明不存在");
        if (city != null && !city.equals(String.valueOf(rows.get(0).get("city")))) {
            return Result.fail(403, "无权跨市州操作");
        }
        String status = rows.get(0).get("epd_status") == null ? "" : String.valueOf(rows.get(0).get("epd_status"));
        // 幂等：已通过的重复审批直接返回成功，不再重复写核查记录
        if ("VERIFIED".equals(status)) {
            return Result.ok(Map.of("approved", true, "id", id, "status", "VERIFIED", "already", true));
        }
        if (!"DECLARED".equals(status)) {
            return Result.fail(409, "当前状态 " + status + " 不允许审核通过（仅 DECLARED 可审核）");
        }
        // 带状态条件更新：并发重复提交只有一次能生效，避免写两条 EPD_APPROVED 记录
        int n = jdbc.update("UPDATE ent_product_footprint SET epd_status='VERIFIED' WHERE id=? AND deleted=0 AND epd_status='DECLARED'", eid);
        if (n == 0) return Result.fail(409, "状态已变化，请刷新后重试");
        // 自动记一条核查结论到 gov_verification_finding（category=EPD_ISSUANCE 代表 EPD 整改场景），与状态变更同事务
        jdbc.update("INSERT INTO gov_verification_finding (task_id,org_id,task_no,ent_name,category,finding_type,content,risk,owner,deadline,status) "
                        + "SELECT NULL,f.org_id,CONCAT('EPD-', CAST(f.id AS CHAR)),o.name,'EPD_ISSUANCE','EPD_APPROVED',?, '低', NULL, NULL, 'CLOSED' "
                        + "FROM ent_product_footprint f JOIN sys_org o ON o.id=f.org_id WHERE f.id=? AND f.deleted=0",
                comment == null ? "EPD 声明审核通过，可进入签发环节" : comment,
                eid);
        return Result.ok(Map.of("approved", true, "id", id, "status", "VERIFIED"));
    }

    /** EPD 审核驳回 → REJECTED，可触发整改（市州隔离） */
    @PostMapping("/epd-reject")
    @Transactional
    public Result<Map<String, Object>> epdReject(@RequestBody Map<String, Object> body) {
        Object id = body.get("id");
        if (id == null) return Result.fail(400, "id 不能为空");
        long eid = ((Number) id).longValue();
        String reason = body.get("reason") == null ? "省厅核查不通过" : body.get("reason").toString();
        String city = DataScopeContext.regionCity();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT f.epd_status, o.city FROM ent_product_footprint f JOIN sys_org o ON o.id=f.org_id AND o.deleted=0 "
                        + "WHERE f.id=? AND f.deleted=0", eid);
        if (rows.isEmpty()) return Result.fail(404, "EPD 声明不存在");
        if (city != null && !city.equals(String.valueOf(rows.get(0).get("city")))) {
            return Result.fail(403, "无权跨市州操作");
        }
        String status = rows.get(0).get("epd_status") == null ? "" : String.valueOf(rows.get(0).get("epd_status"));
        // 幂等：已驳回的重复操作直接返回，不再重复生成整改项
        if ("REJECTED".equals(status)) {
            return Result.ok(Map.of("rejected", true, "id", id, "reason", reason, "status", "REJECTED", "already", true));
        }
        if (!"DECLARED".equals(status)) {
            return Result.fail(409, "当前状态 " + status + " 不允许驳回（仅 DECLARED 可驳回）");
        }
        int n = jdbc.update("UPDATE ent_product_footprint SET epd_status='REJECTED' WHERE id=? AND deleted=0 AND epd_status='DECLARED'", eid);
        if (n == 0) return Result.fail(409, "状态已变化，请刷新后重试");
        // 驳回时自动生成一条 OPEN 状态的整改发现项（EPD_ISSUANCE），与状态变更同事务
        jdbc.update("INSERT INTO gov_verification_finding (task_id,org_id,task_no,ent_name,category,finding_type,content,risk,owner,deadline,status) "
                        + "SELECT NULL,f.org_id,CONCAT('EPD-REJECT-', CAST(f.id AS CHAR)),o.name,'EPD_ISSUANCE','EPD_REJECTED',?, '高', NULL, NULL, 'OPEN' "
                        + "FROM ent_product_footprint f JOIN sys_org o ON o.id=f.org_id WHERE f.id=? AND f.deleted=0",
                reason, eid);
        return Result.ok(Map.of("rejected", true, "id", id, "reason", reason, "status", "REJECTED"));
    }
}
