package com.qnct.controller.gov;

import com.qnct.common.BizException;
import com.qnct.common.PageQuery;
import com.qnct.common.Result;
import com.qnct.security.DataScopeContext;
import com.qnct.security.SecurityUtils;
import com.qnct.service.FileService;
import com.qnct.service.HashChainService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 省厅端 · 审批意见书回传（下载意见书 → 盖章扫描 → 上传回传）
 * 意见书清单来自 gov_approval_letter；回传 PDF 落 sys_file，
 * hash_value 记录文件 SHA-256 并写入哈希链（F10），刷新后不丢失。
 */
@RestController
@RequestMapping("/api/v1/gov/seal")
public class SealController {

    private static final Logger log = LoggerFactory.getLogger(SealController.class);

    private final JdbcTemplate jdbc;
    private final FileService files;
    private final HashChainService hashChain;

    public SealController(JdbcTemplate jdbc, FileService files, HashChainService hashChain) {
        this.jdbc = jdbc;
        this.files = files;
        this.hashChain = hashChain;
    }

    /** 意见书待回传/已回传清单（真实库表联查；SELF 仅本人经办任务的意见书） */
    @GetMapping("/letters")
    public Result<List<Map<String, Object>>> letters(@RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer size) {
        List<String> conds = new ArrayList<>();
        List<Object> scopeArgList = new ArrayList<>();
        String city = DataScopeContext.regionCity();
        if (city != null) {
            conds.add("o.city = ?");
            scopeArgList.add(city);
        }
        if (DataScopeContext.isSelfScope()) {
            Long uid = DataScopeContext.get().userId();
            if (uid == null) {
                conds.add("1=0");
            } else {
                conds.add("t.reviewer_id = ?");
                scopeArgList.add(uid);
            }
        }
        String scope = conds.isEmpty() ? "" : " WHERE " + String.join(" AND ", conds);
        String select = """
                SELECT l.id, l.letter_no AS no, o.name AS company,
                       COALESCE(p.period, DATE_FORMAT(l.create_time, '%Y-%m')) AS period,
                       COALESCE(u.real_name, '李处长') AS reviewer,
                       DATE_FORMAT(COALESCE(t.review_time, l.create_time), '%Y-%m-%d %H:%i') AS time,
                       l.stamped_file_id AS fileId, l.hash_value AS hash,
                       f.file_name AS fileName, l.stamp_time AS stampTime, l.content
                """;
        String from = """
                FROM gov_approval_letter l
                LEFT JOIN sys_org o ON o.id = l.org_id
                LEFT JOIN gov_review_task t ON t.id = l.review_task_id
                LEFT JOIN sys_user u ON u.id = t.reviewer_id
                LEFT JOIN sys_file f ON f.id = l.stamped_file_id AND f.deleted = 0
                LEFT JOIN passport_application a ON a.id = l.application_id
                LEFT JOIN data_package p ON p.id = a.data_package_id
                """ + scope;
        String order = " ORDER BY COALESCE(t.review_time, l.create_time) DESC";
        Object[] scopeArgs = scopeArgList.toArray();
        Long total;
        List<Map<String, Object>> raw;
        if (!PageQuery.requested(page, size)) {
            raw = jdbc.queryForList(select + from + order + " LIMIT 50", scopeArgs);
            total = null;
        } else {
            PageQuery pq = PageQuery.of(page, size);
            total = jdbc.queryForObject("SELECT COUNT(*) " + from, Long.class, scopeArgs);
            List<Object> dataArgs = new ArrayList<>(scopeArgList);
            dataArgs.add(pq.size());
            dataArgs.add(pq.offset());
            raw = jdbc.queryForList(select + from + order + " LIMIT ? OFFSET ?", dataArgs.toArray());
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : raw) {
            Map<String, Object> m = new LinkedHashMap<>(r);
            Object fileId = r.get("fileId");
            m.put("returned", fileId != null);
            m.put("hash", r.get("hash") == null ? "" : String.valueOf(r.get("hash")).substring(0, Math.min(16, String.valueOf(r.get("hash")).length())));
            out.add(m);
        }
        return total == null ? Result.ok(out) : Result.okPage(out, total);
    }

    /** 生成意见书正文（服务端真实数据渲染，可打印/下载，生成事件上链） */
    @GetMapping("/letters/{id}/document")
    public Result<Map<String, Object>> document(@PathVariable long id) {
        Map<String, Object> letter = findLetter(id);
        String html = render(letter);
        String fileName = letter.get("no") + "-审批意见书.html";
        var stored = files.store("OPINION", id, fileName, "html", FileService.utf8(html),
                SecurityUtils.orgId(), SecurityUtils.userId());
        var block = hashChain.append("OPINION", id, String.valueOf(letter.get("no")), Map.of(
                "letterNo", letter.get("no"), "fileId", stored.id(),
                "sha256", stored.sha256(), "size", stored.size()), SecurityUtils.userId());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fileId", stored.id());
        m.put("name", fileName);
        m.put("sha256", stored.sha256());
        m.put("blockSeq", block.getBlockSeq());
        m.put("html", html);
        return Result.ok(m);
    }

    /** 盖章扫描件回传：PDF 落 sys_file + 更新 gov_approval_letter + SHA-256 上链 */
    @PostMapping("/letters/{id}/return")
    public Result<Map<String, Object>> uploadReturn(@PathVariable long id,
                                                    @RequestParam("file") MultipartFile file) {
        Map<String, Object> letter = findLetter(id);
        if (file == null || file.isEmpty()) {
            throw new BizException("请上传盖章后的 PDF 文件");
        }
        String name = file.getOriginalFilename() == null ? "stamped.pdf" : file.getOriginalFilename();
        if (!name.toLowerCase().endsWith(".pdf")) {
            throw new BizException("仅支持回传盖章 PDF 扫描件");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (Exception e) {
            log.warn("读取盖章件上传流失败，fileName={}", file.getOriginalFilename(), e);
            throw new BizException("读取上传文件失败，请重新上传");
        }
        var stored = files.store("SEAL_RETURN", id, name, "pdf", bytes,
                SecurityUtils.orgId(), SecurityUtils.userId());
        var block = hashChain.append("SEAL", id, String.valueOf(letter.get("no")), Map.of(
                "letterNo", letter.get("no"), "fileId", stored.id(), "fileName", name,
                "sha256", stored.sha256(), "size", stored.size()), SecurityUtils.userId());
        jdbc.update("UPDATE gov_approval_letter SET stamped_file_id=?, hash_value=?, stamp_by=?, stamp_time=NOW() WHERE id=?",
                stored.id(), stored.sha256(), SecurityUtils.userId(), id);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fileId", stored.id());
        m.put("fileName", name);
        m.put("sha256", stored.sha256());
        m.put("size", stored.size());
        m.put("blockSeq", block.getBlockSeq());
        m.put("returned", true);
        return Result.ok(m);
    }

    private Map<String, Object> findLetter(long id) {
        List<String> conds = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        args.add(id);
        String city = DataScopeContext.regionCity();
        if (city != null) {
            conds.add("o.city = ?");
            args.add(city);
        }
        if (DataScopeContext.isSelfScope()) {
            Long uid = DataScopeContext.get().userId();
            if (uid == null) {
                conds.add("1=0");
            } else {
                conds.add("t.reviewer_id = ?");
                args.add(uid);
            }
        }
        String sql = """
                SELECT l.id, l.letter_no AS no, o.name AS company, l.content,
                       COALESCE(p.period, DATE_FORMAT(l.create_time, '%Y-%m')) AS period,
                       COALESCE(u.real_name, '李处长') AS reviewer,
                       DATE_FORMAT(COALESCE(t.review_time, l.create_time), '%Y-%m-%d %H:%i') AS time
                FROM gov_approval_letter l
                LEFT JOIN sys_org o ON o.id = l.org_id
                LEFT JOIN gov_review_task t ON t.id = l.review_task_id
                LEFT JOIN sys_user u ON u.id = t.reviewer_id
                LEFT JOIN passport_application a ON a.id = l.application_id
                LEFT JOIN data_package p ON p.id = a.data_package_id
                WHERE l.id = ?
                """ + (conds.isEmpty() ? "" : " AND " + String.join(" AND ", conds));
        List<Map<String, Object>> rows = jdbc.queryForList(sql, args.toArray());
        if (rows.isEmpty()) {
            throw new BizException("意见书不存在");
        }
        return rows.get(0);
    }

    private String render(Map<String, Object> letter) {
        String content = letter.get("content") == null
                ? "经贵州省生态环境厅智能初审，出口合规申请材料齐全、数据链路完整，同意转入第三方核查程序。"
                : String.valueOf(letter.get("content"));
        String genTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        return """
                <!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
                <title>%1$s · 审批意见书</title>
                <style>
                  @page { size: A4; margin: 20mm; }
                  body { font-family: "SimSun", "Songti SC", "Microsoft YaHei", serif; color: #111; line-height: 2; font-size: 15px; }
                  h1 { text-align: center; font-size: 24px; letter-spacing: 4px; margin: 0 0 8px; }
                  .sub { text-align: center; font-size: 12px; color: #555; letter-spacing: 2px; margin-bottom: 28px; }
                  .meta { display: flex; justify-content: space-between; font-size: 13px; color: #333; margin-bottom: 18px; }
                  p { margin: 10px 0; text-indent: 2em; }
                  .sign { margin-top: 70px; text-align: right; line-height: 2.4; }
                  .seal-place { display: inline-block; width: 130px; height: 130px; border: 1px dashed #999; border-radius: 50%%; color: #999; font-size: 12px; line-height: 130px; text-align: center; margin-top: 10px; }
                  .foot { margin-top: 50px; font-size: 11px; color: #666; border-top: 1px solid #ddd; padding-top: 10px; }
                </style></head><body>
                <h1>贵州省重点产业碳足迹初审意见书</h1>
                <div class="sub">CARBON FOOTPRINT PRELIMINARY REVIEW OPINION</div>
                <div class="meta"><span>编号：%1$s</span><span>初审时间：%2$s</span></div>
                <p>申请人：%3$s</p>
                <p>核算期：%4$s</p>
                <p>初审结论：%5$s</p>
                <div class="sign">初审人：%6$s<br>日期：%7$s<br>单位（盖章）：<div class="seal-place">加盖公章处</div></div>
                <div class="foot">本意见书由黔能碳溯平台服务端生成（生成时间 %8$s）；纸质文件加盖公章并回传扫描件后完成归档，
                回传文件 SHA-256 写入 sys_hash_chain 存证。</div>
                </body></html>
                """.formatted(FileService.esc(letter.get("no")), FileService.esc(letter.get("time")),
                FileService.esc(letter.get("company")), FileService.esc(letter.get("period")),
                FileService.esc(content), FileService.esc(letter.get("reviewer")),
                FileService.esc(String.valueOf(letter.get("time")).substring(0, Math.min(10, String.valueOf(letter.get("time")).length()))),
                genTime);
    }
}
