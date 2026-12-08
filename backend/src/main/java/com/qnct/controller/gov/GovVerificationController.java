package com.qnct.controller.gov;

import com.qnct.common.BizException;
import com.qnct.common.PageQuery;
import com.qnct.common.Result;
import com.qnct.security.DataScopeContext;
import com.qnct.security.SecurityUtils;
import com.qnct.service.FileService;
import com.qnct.service.HashChainService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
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
    private final FileService files;
    private final HashChainService hashChain;

    public GovVerificationController(JdbcTemplate jdbc, FileService files, HashChainService hashChain) {
        this.jdbc = jdbc;
        this.files = files;
        this.hashChain = hashChain;
    }

    /** 核查任务列表（含发现项数量）；传 page/size 时分页返回 total */
    @GetMapping("/tasks")
    public Result<List<Map<String, Object>>> tasks(@RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer size) {
        try {
            String city = DataScopeContext.regionCity();
            List<Object> scopeArgList = new ArrayList<>();
            StringBuilder scope = new StringBuilder(" WHERE t.deleted=0");
            if (city != null) {
                scope.append(" AND o.city=?");
                scopeArgList.add(city);
            }
            if (DataScopeContext.isSelfScope()) {
                Long uid = DataScopeContext.get().userId();
                if (uid == null) {
                    scope.append(" AND 1=0");
                } else {
                    scope.append(" AND (t.executor_id=? OR t.leader_id=?)");
                    scopeArgList.add(uid);
                    scopeArgList.add(uid);
                }
            }
            String select = "SELECT t.id, t.task_no, t.title, t.org_id, t.type, t.status, t.plan_start, t.plan_end, t.address, t.`desc`, "
                    + "(SELECT COUNT(*) FROM gov_verification_finding f WHERE f.task_id=t.id AND f.deleted=0) AS finding_count, "
                    + "(SELECT COUNT(*) FROM gov_verification_finding f WHERE f.task_id=t.id AND f.deleted=0 AND f.status='OPEN') AS open_count ";
            String from = "FROM gov_inspection_task t JOIN sys_org o ON o.id=t.org_id AND o.deleted=0 " + scope;
            Object[] scopeArgs = scopeArgList.toArray();
            if (!PageQuery.requested(page, size)) {
                String sql = select + from + " ORDER BY t.id DESC LIMIT 50";
                return Result.ok(jdbc.queryForList(sql, scopeArgs));
            }
            PageQuery pq = PageQuery.of(page, size);
            Long total = jdbc.queryForObject("SELECT COUNT(*) " + from, Long.class, scopeArgs);
            List<Object> dataArgs = new ArrayList<>(scopeArgList);
            dataArgs.add(pq.size());
            dataArgs.add(pq.offset());
            String sql = select + from + " ORDER BY t.id DESC LIMIT ? OFFSET ?";
            return Result.okPage(jdbc.queryForList(sql, dataArgs.toArray()), total == null ? 0 : total);
        } catch (Exception e) {
            return Result.ok(List.of());
        }
    }

    /** 工作台概览：任务状态、发现项闭环情况（SELF 仅本人执行/负责的核查任务） */
    @GetMapping("/summary")
    public Result<Map<String, Object>> summary() {
        Map<String, Object> m = new LinkedHashMap<>();
        String city = DataScopeContext.regionCity();
        Long selfUserId = DataScopeContext.isSelfScope() ? DataScopeContext.get().userId() : null;
        boolean selfNoUser = DataScopeContext.isSelfScope() && selfUserId == null;
        try {
            StringBuilder taskScope = new StringBuilder(" WHERE t.deleted=0");
            List<Object> taskArgs = new ArrayList<>();
            if (city != null) {
                taskScope.append(" AND o.city=?");
                taskArgs.add(city);
            }
            if (selfNoUser) {
                taskScope.append(" AND 1=0");
            } else if (selfUserId != null) {
                taskScope.append(" AND (t.executor_id=? OR t.leader_id=?)");
                taskArgs.add(selfUserId);
                taskArgs.add(selfUserId);
            }
            String taskSql = "SELECT COUNT(*) task_total, SUM(t.status='DONE') task_done, "
                    + "SUM(t.status='DOING') task_doing, SUM(t.status='PENDING') task_pending "
                    + "FROM gov_inspection_task t JOIN sys_org o ON o.id=t.org_id AND o.deleted=0 " + taskScope;
            Map<String, Object> t = taskArgs.isEmpty()
                    ? jdbc.queryForMap(taskSql)
                    : jdbc.queryForMap(taskSql, taskArgs.toArray());
            m.putAll(t);
            // org_id 在 V31 统一回填，任务类与 EPD（task_id 为 NULL）发现项都能按市州过滤
            StringBuilder findingScope = new StringBuilder();
            List<Object> findingArgs = new ArrayList<>();
            if (city != null) {
                findingScope.append(" AND f.org_id IN (SELECT id FROM sys_org WHERE deleted=0 AND city=?)");
                findingArgs.add(city);
            }
            if (selfNoUser) {
                findingScope.append(" AND 1=0");
            } else if (selfUserId != null) {
                findingScope.append(" AND f.task_id IN (SELECT id FROM gov_inspection_task "
                        + "WHERE deleted=0 AND (executor_id=? OR leader_id=?))");
                findingArgs.add(selfUserId);
                findingArgs.add(selfUserId);
            }
            String findingSql = "SELECT COUNT(*) finding_total, SUM(f.status='OPEN') open_count, "
                    + "SUM(f.status='CLOSED') closed_count FROM gov_verification_finding f "
                    + "WHERE f.deleted=0" + findingScope;
            Map<String, Object> f = findingArgs.isEmpty()
                    ? jdbc.queryForMap(findingSql)
                    : jdbc.queryForMap(findingSql, findingArgs.toArray());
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
            if (DataScopeContext.isSelfScope()) {
                Long uid = DataScopeContext.get().userId();
                if (uid == null) {
                    where.append(" AND 1=0");
                } else {
                    where.append(" AND task_id IN (SELECT id FROM gov_inspection_task "
                            + "WHERE deleted=0 AND (executor_id=? OR leader_id=?))");
                    args.add(uid);
                    args.add(uid);
                }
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
        boolean self = DataScopeContext.isSelfScope();
        Long selfUserId = self ? DataScopeContext.get().userId() : null;
        Long orgId = null;
        if (taskId != null) {
            List<Map<String, Object>> owner = jdbc.queryForList(
                    "SELECT t.org_id, o.city, t.executor_id, t.leader_id FROM gov_inspection_task t "
                            + "JOIN sys_org o ON o.id=t.org_id AND o.deleted=0 "
                            + "WHERE t.id=? AND t.deleted=0", taskId);
            if (owner.isEmpty() || owner.get(0).get("city") == null) {
                return Result.fail(404, "核查任务不存在");
            }
            if (city != null && !city.equals(String.valueOf(owner.get(0).get("city")))) {
                return Result.fail(403, "无权跨市州操作");
            }
            if (self && !ownsTask(owner.get(0), selfUserId)) {
                return Result.fail(403, "SELF 账号仅可为本人负责的核查任务新增发现项");
            }
            orgId = ((Number) owner.get(0).get("org_id")).longValue();
        } else if (entName != null && !entName.isBlank()) {
            if (self) {
                return Result.fail(403, "SELF 账号仅可为本人负责的核查任务新增发现项");
            }
            List<Map<String, Object>> orgs = jdbc.queryForList(
                    "SELECT id, city FROM sys_org WHERE name=? AND deleted=0 ORDER BY id LIMIT 1", entName);
            if (orgs.isEmpty()) {
                return Result.fail(404, "企业不存在：" + entName);
            }
            if (city != null && !city.equals(String.valueOf(orgs.get(0).get("city")))) {
                return Result.fail(403, "无权跨市州操作");
            }
            orgId = ((Number) orgs.get(0).get("id")).longValue();
        } else if (self) {
            return Result.fail(403, "SELF 账号仅可为本人负责的核查任务新增发现项");
        }
        String category = body.get("category") == null ? "FINDING" : body.get("category").toString();
        String risk = body.get("risk") == null ? "中" : body.get("risk").toString();
        // 整改期限与责任人为可选项，空串直接写 DATE 列会触发 Incorrect date value
        jdbc.update("INSERT INTO gov_verification_finding (task_id,org_id,task_no,ent_name,category,content,risk,owner,deadline,status) VALUES (?,?,?,?,?,?,?,?,?, 'OPEN')",
                taskId, orgId, body.get("taskNo"), entName, category, content, risk,
                nullIfBlank(body.get("owner")), nullIfBlank(body.get("deadline")));
        return Result.ok(Map.of("saved", true, "category", category));
    }

    /** 整改闭环：关闭发现项（市州隔离；SELF 仅本人负责任务下的发现项） */
    @PostMapping("/findings/{id}/close")
    public Result<Map<String, Object>> close(@PathVariable Long id) {
        String city = DataScopeContext.regionCity();
        boolean self = DataScopeContext.isSelfScope();
        Long selfUserId = self ? DataScopeContext.get().userId() : null;
        if (city != null || self) {
            List<Map<String, Object>> owner = jdbc.queryForList(
                    "SELECT o.city, t.executor_id, t.leader_id FROM gov_verification_finding f "
                            + "LEFT JOIN gov_inspection_task t ON t.id=f.task_id AND t.deleted=0 "
                            + "LEFT JOIN sys_org o ON o.id=COALESCE(f.org_id,t.org_id) AND o.deleted=0 "
                            + "WHERE f.id=? AND f.deleted=0", id);
            if (owner.isEmpty()) return Result.fail(404, "发现项不存在");
            if (city != null && !city.equals(String.valueOf(owner.get(0).get("city")))) {
                return Result.fail(403, "无权跨市州操作");
            }
            if (self && !ownsTask(owner.get(0), selfUserId)) {
                return Result.fail(403, "SELF 账号仅可关闭本人负责核查任务下的发现项");
            }
        }
        int n = jdbc.update("UPDATE gov_verification_finding SET status='CLOSED' WHERE id=? AND deleted=0", id);
        if (n == 0) {
            return Result.fail(404, "发现项不存在");
        }
        return Result.ok(Map.of("closed", true, "id", id));
    }

    /** 可选文本参数为空串/空白时按 NULL 入库，避免 DATE 列写入 '' 报错。 */
    private Object nullIfBlank(Object value) {
        if (value == null || !(value instanceof CharSequence)) {
            return value;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }

    private boolean ownsTask(Map<String, Object> row, Long userId) {
        if (userId == null) return false;
        return userId.equals(asLong(row.get("executor_id"))) || userId.equals(asLong(row.get("leader_id")));
    }

    private Long asLong(Object value) {
        if (value instanceof Number n) return n.longValue();
        if (value == null) return null;
        try {
            return Long.valueOf(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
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
        if (DataScopeContext.isSelfScope()) {
            return PageQuery.requested(page, size)
                    ? Result.okPage(List.<Map<String, Object>>of(), 0)
                    : Result.ok(List.<Map<String, Object>>of());
        }
        try {
            String city = DataScopeContext.regionCity();
            String select = "SELECT f.id, f.product_name, f.functional_unit, f.period, f.output_qty, "
                    + "f.total_co2e, f.per_unit, f.standard, f.boundary, f.epd_no, f.epd_status, "
                    + "f.epd_file_id, f.epd_verify_hash, f.epd_issue_time, "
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
        if (DataScopeContext.isSelfScope()) {
            return Result.fail(403, "SELF 执法员账号无 EPD 核查权限");
        }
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
        if (DataScopeContext.isSelfScope()) {
            return Result.fail(403, "SELF 执法员账号无 EPD 核查权限");
        }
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

    /**
     * EPD 核查通过（VERIFIED）后签发证书：
     * 渲染 A4 HTML → sys_file 落库 → SHA-256 写哈希链；同一记录幂等，重复调用返回已签发文件。
     */
    @PostMapping("/epd/{id}/issue")
    @Transactional
    public Result<Map<String, Object>> epdIssue(@PathVariable Long id) {
        if (DataScopeContext.isSelfScope()) {
            return Result.fail(403, "SELF 执法员账号无 EPD 签发权限");
        }
        Long userId = SecurityUtils.userId();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT f.*, o.name AS org_name, o.city FROM ent_product_footprint f "
                        + "JOIN sys_org o ON o.id=f.org_id AND o.deleted=0 "
                        + "WHERE f.id=? AND f.deleted=0 FOR UPDATE", id);
        if (rows.isEmpty()) return Result.fail(404, "EPD 声明不存在");
        Map<String, Object> row = rows.get(0);
        String city = DataScopeContext.regionCity();
        if (city != null && !city.equals(String.valueOf(row.get("city")))) {
            return Result.fail(403, "无权跨市州操作");
        }
        String status = row.get("epd_status") == null ? "" : String.valueOf(row.get("epd_status"));
        if (!"VERIFIED".equals(status)) {
            return Result.fail(409, "当前状态 " + status + " 不允许签发（仅 VERIFIED 可签发）");
        }
        Object existingFileId = row.get("epd_file_id");
        if (existingFileId != null) {
            Map<String, Object> cached = new LinkedHashMap<>();
            cached.put("fileId", ((Number) existingFileId).longValue());
            cached.put("epdNo", row.get("epd_no"));
            cached.put("sha256", row.get("epd_verify_hash"));
            cached.put("cached", true);
            cached.put("msg", "EPD 证书已签发，可直接下载");
            return Result.ok(cached);
        }
        String epdNo = row.get("epd_no") == null || String.valueOf(row.get("epd_no")).isBlank()
                ? "EPD-CN-" + java.time.Year.now() + "-" + String.format("%05d", id)
                : String.valueOf(row.get("epd_no"));
        Long orgId = ((Number) row.get("org_id")).longValue();
        String html = renderEpdCertificate(row, epdNo);
        String fileName = epdNo + "_EPD环境声明.html";
        var stored = files.store("EPD_CERT", id, fileName, "html",
                FileService.utf8(html), orgId, userId);
        int updated = jdbc.update(
                "UPDATE ent_product_footprint SET epd_no=?, epd_file_id=?, epd_verify_hash=?, "
                        + "epd_issue_by=?, epd_issue_time=NOW() "
                        + "WHERE id=? AND deleted=0 AND epd_status='VERIFIED'",
                epdNo, stored.id(), stored.sha256(), userId, id);
        if (updated == 0) {
            return Result.fail(409, "状态已变化，请刷新后重试");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("epdNo", epdNo);
        payload.put("orgId", orgId);
        payload.put("orgName", row.get("org_name"));
        payload.put("productName", row.get("product_name"));
        payload.put("period", row.get("period"));
        payload.put("perUnit", row.get("per_unit"));
        payload.put("fileId", stored.id());
        payload.put("fileName", fileName);
        payload.put("sha256", stored.sha256());
        var block = hashChain.append("EPD_CERT", id, epdNo, payload, userId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("fileId", stored.id());
        out.put("epdNo", epdNo);
        out.put("fileName", fileName);
        out.put("sha256", stored.sha256());
        out.put("size", stored.size());
        out.put("blockSeq", block.getBlockSeq());
        out.put("chainHash", block.getDataHash());
        out.put("msg", "EPD 证书已落库 sys_file 并写入哈希链；下载后可用浏览器「打印 → 另存为 PDF」归档");
        return Result.ok(out);
    }

    private String renderEpdCertificate(Map<String, Object> row, String epdNo) {
        String issueTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        String output = decimalText(row.get("output_qty"));
        String total = decimalText(row.get("total_co2e"));
        String perUnit = decimalText(row.get("per_unit"));
        return """
                <!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
                <title>%1$s EPD 环境产品声明</title>
                <style>
                  @page { size: A4; margin: 18mm; }
                  body { font-family: "Microsoft YaHei", "PingFang SC", sans-serif; color: #1a2433; font-size: 13px; line-height: 1.8; }
                  h1 { text-align: center; font-size: 24px; letter-spacing: 5px; margin: 0 0 4px; }
                  .sub { text-align: center; font-size: 11px; color: #66738a; letter-spacing: 2px; margin-bottom: 24px; }
                  .frame { border: 3px double #0b7a55; border-radius: 10px; padding: 26px 30px; }
                  .no { text-align: center; font-size: 17px; font-weight: 700; color: #0b7a55; margin-bottom: 16px; }
                  table { width: 100%%; border-collapse: collapse; font-size: 13px; }
                  th, td { border: 1px solid #d7e0ec; padding: 8px 10px; }
                  th { background: #eef4fa; width: 32%%; text-align: left; }
                  .foot { margin-top: 22px; font-size: 11px; color: #66738a; border-top: 1px solid #d7e0ec; padding-top: 10px; }
                </style></head><body>
                <h1>EPD 环境产品声明</h1>
                <div class="sub">ENVIRONMENTAL PRODUCT DECLARATION · ISO 14067 / GB/T 24067</div>
                <div class="frame">
                  <div class="no">声明编号：%1$s</div>
                  <table>
                    <tr><th>声明企业</th><td>%2$s</td></tr>
                    <tr><th>产品名称</th><td>%3$s</td></tr>
                    <tr><th>功能单位</th><td>%4$s</td></tr>
                    <tr><th>核算期</th><td>%5$s</td></tr>
                    <tr><th>系统边界</th><td>%6$s</td></tr>
                    <tr><th>核算标准</th><td>%7$s</td></tr>
                    <tr><th>核算产量</th><td>%8$s</td></tr>
                    <tr><th>总碳足迹</th><td><b>%9$s kgCO₂e</b></td></tr>
                    <tr><th>单位产品碳足迹</th><td><b>%10$s kgCO₂e / 功能单位</b></td></tr>
                    <tr><th>核查状态</th><td>省厅核查通过（VERIFIED）</td></tr>
                    <tr><th>签发时间</th><td>%11$s</td></tr>
                    <tr><th>签发方</th><td>黔能碳溯平台 · 省级 EPD 核查与签发</td></tr>
                  </table>
                </div>
                <div class="foot">本声明依据企业提交的产品碳足迹核算结果与省厅核查结论签发。
                证书文件 SHA-256 与区块号已写入 sys_hash_chain 存证，篡改任一字段验链必失败。
                声明编号 %1$s · 生成时间 %11$s。</div>
                </body></html>
                """.formatted(
                FileService.esc(epdNo),
                FileService.esc(text(row.get("org_name"))),
                FileService.esc(text(row.get("product_name"))),
                FileService.esc(text(row.get("functional_unit"))),
                FileService.esc(text(row.get("period"))),
                FileService.esc(text(row.get("boundary"))),
                FileService.esc(text(row.get("standard"))),
                FileService.esc(output),
                FileService.esc(total),
                FileService.esc(perUnit),
                issueTime);
    }

    private String text(Object value) {
        return value == null ? "—" : String.valueOf(value);
    }

    private String decimalText(Object value) {
        if (value == null) return "—";
        try {
            return new BigDecimal(String.valueOf(value)).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException e) {
            return String.valueOf(value);
        }
    }
}
