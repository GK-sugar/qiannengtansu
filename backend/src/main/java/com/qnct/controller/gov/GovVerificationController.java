package com.qnct.controller.gov;

import com.qnct.common.Result;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 省厅端 · 核查工作台（G8.1）
 * 抽样计划 → 核查发现 → 整改（CAP）→ 核查声明，全流程挂在工作台任务下；
 * 任务来源复用 gov_inspection_task，发现项落 gov_verification_finding。
 */
@RestController
@RequestMapping("/api/v1/gov/verification")
public class GovVerificationController {

    private final JdbcTemplate jdbc;

    public GovVerificationController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 核查任务列表（含发现项数量） */
    @GetMapping("/tasks")
    public Result<List<Map<String, Object>>> tasks() {
        try {
            return Result.ok(jdbc.queryForList(
                    "SELECT t.id, t.task_no, t.title, t.org_id, t.type, t.status, t.plan_start, t.plan_end, t.address, t.`desc`, "
                            + "(SELECT COUNT(*) FROM gov_verification_finding f WHERE f.task_id=t.id AND f.deleted=0) AS finding_count, "
                            + "(SELECT COUNT(*) FROM gov_verification_finding f WHERE f.task_id=t.id AND f.deleted=0 AND f.status='OPEN') AS open_count "
                            + "FROM gov_inspection_task t WHERE t.deleted=0 ORDER BY t.id DESC LIMIT 50"));
        } catch (Exception e) {
            return Result.ok(List.of());
        }
    }

    /** 工作台概览：任务状态、发现项闭环情况 */
    @GetMapping("/summary")
    public Result<Map<String, Object>> summary() {
        Map<String, Object> m = new LinkedHashMap<>();
        try {
            Map<String, Object> t = jdbc.queryForMap(
                    "SELECT COUNT(*) task_total, SUM(status='DONE') task_done, SUM(status='DOING') task_doing, SUM(status='PENDING') task_pending FROM gov_inspection_task WHERE deleted=0");
            m.putAll(t);
            Map<String, Object> f = jdbc.queryForMap(
                    "SELECT COUNT(*) finding_total, SUM(status='OPEN') open_count, SUM(status='CLOSED') closed_count FROM gov_verification_finding WHERE deleted=0");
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
                                                      @RequestParam(required = false) String status) {
        try {
            if (taskId != null) {
                return Result.ok(jdbc.queryForList(
                        "SELECT * FROM gov_verification_finding WHERE task_id=? AND deleted=0 ORDER BY id DESC", taskId));
            }
            if (status != null && !status.isBlank()) {
                return Result.ok(jdbc.queryForList(
                        "SELECT * FROM gov_verification_finding WHERE status=? AND deleted=0 ORDER BY id DESC LIMIT 100", status));
            }
            return Result.ok(jdbc.queryForList(
                    "SELECT * FROM gov_verification_finding WHERE deleted=0 ORDER BY id DESC LIMIT 100"));
        } catch (Exception e) {
            return Result.ok(List.of());
        }
    }

    /** 新增抽样计划 / 核查发现 / 整改要求 / 核查声明 */
    @PostMapping("/findings")
    public Result<Map<String, Object>> addFinding(@RequestBody Map<String, Object> body) {
        String content = body.get("content") == null ? "" : body.get("content").toString().trim();
        if (content.isBlank()) {
            return Result.fail(400, "内容 content 不能为空");
        }
        String category = body.get("category") == null ? "FINDING" : body.get("category").toString();
        String risk = body.get("risk") == null ? "中" : body.get("risk").toString();
        try {
            jdbc.update("INSERT INTO gov_verification_finding (task_id,task_no,ent_name,category,content,risk,owner,deadline,status) VALUES (?,?,?,?,?,?,?,?, 'OPEN')",
                    body.get("taskId"), body.get("taskNo"), body.get("entName"), category, content, risk,
                    body.get("owner"), body.get("deadline"));
        } catch (Exception e) {
            return Result.fail(500, "发现项保存失败，请稍后重试");
        }
        return Result.ok(Map.of("saved", true, "category", category));
    }

    /** 整改闭环：关闭发现项 */
    @PostMapping("/findings/{id}/close")
    public Result<Map<String, Object>> close(@PathVariable Long id) {
        try {
            int n = jdbc.update("UPDATE gov_verification_finding SET status='CLOSED' WHERE id=? AND deleted=0", id);
            if (n == 0) {
                return Result.fail(404, "发现项不存在");
            }
        } catch (Exception e) {
            return Result.fail(500, "闭环失败，请稍后重试");
        }
        return Result.ok(Map.of("closed", true, "id", id));
    }
}
