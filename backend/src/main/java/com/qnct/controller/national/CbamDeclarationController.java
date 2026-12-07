package com.qnct.controller.national;

import com.qnct.common.PageQuery;
import com.qnct.common.Result;
import com.qnct.security.SecurityUtils;
import com.qnct.service.FileService;
import com.qnct.service.HashChainService;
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
 * 国家级 · CBAM 企业申报审核：
 *   企业 DRAFT → 提交 SUBMITTED → 国家受理 ACCEPTED（生成受理回执并上链）或驳回 REJECTED。
 */
@RestController
@RequestMapping("/api/v1/national/cbam/declarations")
public class CbamDeclarationController {

    private final JdbcTemplate jdbc;
    private final FileService files;
    private final HashChainService hashChain;

    public CbamDeclarationController(JdbcTemplate jdbc, FileService files, HashChainService hashChain) {
        this.jdbc = jdbc;
        this.files = files;
        this.hashChain = hashChain;
    }

    @GetMapping
    public Result<List<Map<String, Object>>> list(@RequestParam(required = false) Integer year,
                                                  @RequestParam(required = false) String status,
                                                  @RequestParam(required = false) Integer page,
                                                  @RequestParam(required = false) Integer size) {
        StringBuilder where = new StringBuilder(" WHERE d.deleted=0");
        List<Object> args = new ArrayList<>();
        if (year != null) {
            where.append(" AND d.period_year=?");
            args.add(year);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND d.status=?");
            args.add(status);
        }
        String select = "SELECT d.*, o.name AS org_name, o.city "
                + "FROM ent_cbam_declaration d JOIN sys_org o ON o.id=d.org_id AND o.deleted=0 ";
        String order = " ORDER BY d.id DESC";
        if (!PageQuery.requested(page, size)) {
            return Result.ok(jdbc.queryForList(select + where + order + " LIMIT 100", args.toArray()));
        }
        PageQuery pq = PageQuery.of(page, size);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM ent_cbam_declaration d "
                + "JOIN sys_org o ON o.id=d.org_id AND o.deleted=0" + where, Long.class, args.toArray());
        List<Object> dataArgs = new ArrayList<>(args);
        dataArgs.add(pq.size());
        dataArgs.add(pq.offset());
        return Result.okPage(jdbc.queryForList(select + where + order + " LIMIT ? OFFSET ?",
                dataArgs.toArray()), total == null ? 0 : total);
    }

    /** 受理通过：SUBMITTED → ACCEPTED，生成受理回执文件并写入哈希链 */
    @PostMapping("/{id}/approve")
    @Transactional
    public Result<Map<String, Object>> approve(@PathVariable Long id,
                                               @RequestBody(required = false) Map<String, Object> body) {
        String comment = body == null || body.get("comment") == null ? null : body.get("comment").toString();
        Map<String, Object> row = lockDeclaration(id);
        if (row == null) return Result.fail(404, "申报记录不存在");
        String status = str(row.get("status"));
        if ("ACCEPTED".equals(status)) {
            Map<String, Object> already = new LinkedHashMap<>();
            already.put("approved", true);
            already.put("id", id);
            already.put("status", "ACCEPTED");
            already.put("already", true);
            already.put("receiptFileId", row.get("receipt_file_id"));
            return Result.ok(already);
        }
        if (!"SUBMITTED".equals(status)) {
            return Result.fail(409, "当前状态 " + status + " 不允许受理（仅 SUBMITTED 可受理）");
        }
        Long userId = SecurityUtils.userId();
        Long orgId = ((Number) row.get("org_id")).longValue();
        String receiptNo = declarationNo(row);
        String fileName = receiptNo + "_CBAM申报受理回执.html";
        String html = renderReceipt(row, receiptNo);
        var stored = files.store("CBAM_DECL", id, fileName, "html", FileService.utf8(html), orgId, userId);
        int updated = jdbc.update(
                "UPDATE ent_cbam_declaration SET status='ACCEPTED', review_by=?, review_time=NOW(), "
                        + "review_comment=?, receipt_file_id=?, receipt_hash=? "
                        + "WHERE id=? AND deleted=0 AND status='SUBMITTED'",
                userId, comment, stored.id(), stored.sha256(), id);
        if (updated == 0) {
            return Result.fail(409, "状态已变化，请刷新后重试");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("receiptNo", receiptNo);
        payload.put("declarationId", id);
        payload.put("orgId", orgId);
        payload.put("periodYear", row.get("period_year"));
        payload.put("embeddedEmission", row.get("embedded_emission"));
        payload.put("certificateCost", row.get("certificate_cost"));
        payload.put("fileId", stored.id());
        payload.put("fileName", fileName);
        payload.put("sha256", stored.sha256());
        var block = hashChain.append("CBAM_DECL", id, receiptNo, payload, userId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("approved", true);
        out.put("id", id);
        out.put("status", "ACCEPTED");
        out.put("receiptNo", receiptNo);
        out.put("receiptFileId", stored.id());
        out.put("fileName", fileName);
        out.put("sha256", stored.sha256());
        out.put("blockSeq", block.getBlockSeq());
        return Result.ok(out);
    }

    /** 审核驳回：SUBMITTED → REJECTED，记录驳回原因 */
    @PostMapping("/{id}/reject")
    @Transactional
    public Result<Map<String, Object>> reject(@PathVariable Long id,
                                              @RequestBody(required = false) Map<String, Object> body) {
        String reason = body == null || body.get("reason") == null || body.get("reason").toString().isBlank()
                ? "国家级审核不通过" : body.get("reason").toString().trim();
        Map<String, Object> row = lockDeclaration(id);
        if (row == null) return Result.fail(404, "申报记录不存在");
        String status = str(row.get("status"));
        if ("REJECTED".equals(status)) {
            return Result.ok(Map.of("rejected", true, "id", id, "status", "REJECTED", "already", true));
        }
        if (!"SUBMITTED".equals(status)) {
            return Result.fail(409, "当前状态 " + status + " 不允许驳回（仅 SUBMITTED 可驳回）");
        }
        int updated = jdbc.update(
                "UPDATE ent_cbam_declaration SET status='REJECTED', review_by=?, review_time=NOW(), "
                        + "review_comment=? WHERE id=? AND deleted=0 AND status='SUBMITTED'",
                SecurityUtils.userId(), reason, id);
        if (updated == 0) {
            return Result.fail(409, "状态已变化，请刷新后重试");
        }
        return Result.ok(Map.of("rejected", true, "id", id, "status", "REJECTED", "reason", reason));
    }

    private Map<String, Object> lockDeclaration(Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT d.*, o.name AS org_name FROM ent_cbam_declaration d "
                        + "JOIN sys_org o ON o.id=d.org_id AND o.deleted=0 "
                        + "WHERE d.id=? AND d.deleted=0 FOR UPDATE", id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private String declarationNo(Map<String, Object> row) {
        Object year = row.get("period_year");
        return "CBAM-DECL-" + (year == null ? "2026" : year) + "-" + String.format("%06d", ((Number) row.get("id")).longValue());
    }

    private String renderReceipt(Map<String, Object> row, String receiptNo) {
        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        return """
                <!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
                <title>%1$s CBAM 申报受理回执</title>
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
                <h1>CBAM 申报受理回执</h1>
                <div class="sub">EU CARBON BORDER ADJUSTMENT MECHANISM · DECLARATION ACCEPTANCE RECEIPT</div>
                <div class="frame">
                  <div class="no">回执编号：%1$s</div>
                  <table>
                    <tr><th>申报企业</th><td>%2$s</td></tr>
                    <tr><th>申报年度</th><td>%3$s</td></tr>
                    <tr><th>产品名称</th><td>%4$s</td></tr>
                    <tr><th>CN 编码</th><td>%5$s</td></tr>
                    <tr><th>出口量</th><td>%6$s t</td></tr>
                    <tr><th>隐含排放</th><td>%7$s tCO₂e</td></tr>
                    <tr><th>应购证书成本</th><td>%8$s €</td></tr>
                    <tr><th>受理结论</th><td><b>ACCEPTED 已受理</b></td></tr>
                    <tr><th>受理时间</th><td>%9$s</td></tr>
                    <tr><th>受理方</th><td>黔能碳溯平台 · 国家级 CBAM 申报审核</td></tr>
                  </table>
                </div>
                <div class="foot">本回执表示平台已受理企业 CBAM 年度申报，不替代欧盟主管机构决定。
                回执文件 SHA-256 与区块号已写入 sys_hash_chain 存证。回执编号 %1$s · 生成时间 %9$s。</div>
                </body></html>
                """.formatted(
                FileService.esc(receiptNo),
                FileService.esc(str(row.get("org_name"))),
                FileService.esc(str(row.get("period_year"))),
                FileService.esc(str(row.get("product_name"))),
                FileService.esc(str(row.get("cn_code"))),
                FileService.esc(decimal(row.get("export_qty"))),
                FileService.esc(decimal(row.get("embedded_emission"))),
                FileService.esc(decimal(row.get("certificate_cost"))),
                time);
    }

    private String str(Object value) {
        return value == null ? "—" : String.valueOf(value);
    }

    private String decimal(Object value) {
        if (value == null) return "—";
        try {
            return new BigDecimal(String.valueOf(value)).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException e) {
            return String.valueOf(value);
        }
    }
}
