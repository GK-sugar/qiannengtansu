package com.qnct.controller.national;

import com.qnct.common.BizException;
import com.qnct.common.PageQuery;
import com.qnct.common.Result;
import com.qnct.entity.CbamCertificate;
import com.qnct.mapper.CbamCertificateMapper;
import com.qnct.security.SecurityUtils;
import com.qnct.service.FileService;
import com.qnct.service.HashChainService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * CBAM 证书签发（国家级终审端）：
 *   - 核查报告（cbam_verification_report）经国家级审核通过后，签发应购证书；
 *   - 证书编号：CBAM-{YYYY}-{orgId 补零 6 位}-{6位流水}；
 *   - 证书内部 generate verify_hash 供验真核对（编号 + 验真码）；
 *   - 签发即渲染 A4 可打印证书文件落 sys_file，SHA-256 写哈希链，可经 /{id}/pdf 重新下载。
 */
@RestController
@RequestMapping("/api/v1/national/cbam/cert")
public class CbamCertController {

    private static final Logger log = LoggerFactory.getLogger(CbamCertController.class);

    @Qualifier("jdbcTemplate")
    private final JdbcTemplate jdbc;
    private final CbamCertificateMapper mapper;
    private final FileService files;
    private final HashChainService hashChain;
    private final SecureRandom rand = new SecureRandom();

    public CbamCertController(JdbcTemplate jdbc, CbamCertificateMapper mapper,
                              FileService files, HashChainService hashChain) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.files = files;
        this.hashChain = hashChain;
    }

    /** 待签发：CBAM 报告中 review_by 已填（表示已审核通过）且尚未签发证书的 */
    @GetMapping("/pending")
    public Result<List<Map<String, Object>>> pending(@RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer size) {
        String select = "SELECT r.*, o.name AS org_name ";
        String from = "FROM cbam_verification_report r LEFT JOIN sys_org o ON o.id=r.org_id "
                + "LEFT JOIN cbam_certificate c ON c.report_id=r.id "
                + "WHERE c.id IS NULL AND r.review_by IS NOT NULL AND r.deleted=0";
        String order = " ORDER BY r.report_no DESC";
        if (!PageQuery.requested(page, size)) {
            return Result.ok(jdbc.queryForList(select + from + order + " LIMIT 50"));
        }
        PageQuery pq = PageQuery.of(page, size);
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + from, Long.class);
        return Result.okPage(jdbc.queryForList(
                select + from + order + " LIMIT ? OFFSET ?", pq.size(), pq.offset()), total == null ? 0 : total);
    }

    /** 企业下拉（报告登记用） */
    @GetMapping("/orgs")
    public Result<List<Map<String, Object>>> orgs() {
        return Result.ok(jdbc.queryForList(
                "SELECT id, name, city, industry_type FROM sys_org WHERE org_type='ENTERPRISE' AND deleted=0 ORDER BY id"));
    }

    /**
     * 登记核查报告（演示用：国家端录入即视为已审核，进入待签发队列）。
     * purchased_co2e = max(verified - benchmark, 0) × (1 - 免费配额比例)。
     */
    @PostMapping("/reports")
    @Transactional
    public Result<Map<String, Object>> createReport(@RequestBody Map<String, Object> body) {
        try {
            Long orgId = Long.valueOf(String.valueOf(body.get("orgId")));
            int year = Integer.parseInt(String.valueOf(body.get("periodYear")));
            BigDecimal verified = new BigDecimal(String.valueOf(body.get("verifiedCo2e")));
            BigDecimal benchmark = new BigDecimal(String.valueOf(body.get("benchmarkCo2e")));
            BigDecimal free = body.get("freeQuotaPct") == null ? new BigDecimal("0.975")
                    : new BigDecimal(String.valueOf(body.get("freeQuotaPct")));
            BigDecimal eua = body.get("euaPriceEur") == null ? new BigDecimal("87.27")
                    : new BigDecimal(String.valueOf(body.get("euaPriceEur")));
            if (verified.signum() < 0 || benchmark.signum() < 0) return Result.fail(400, "排放量不能为负");
            if (free.compareTo(BigDecimal.ZERO) < 0 || free.compareTo(BigDecimal.ONE) > 0) {
                return Result.fail(400, "免费配额比例应在 0 ~ 1 之间");
            }
            String cnCode = body.get("cnCode") == null ? "" : String.valueOf(body.get("cnCode")).trim();
            String productName = body.get("productName") == null ? "CBAM 产品" : String.valueOf(body.get("productName")).trim();
            String conclusion = body.get("conclusion") == null ? "PASS" : String.valueOf(body.get("conclusion"));
            BigDecimal purchased = verified.subtract(benchmark).max(BigDecimal.ZERO)
                    .multiply(BigDecimal.ONE.subtract(free)).setScale(4, RoundingMode.HALF_UP);
            BigDecimal exceed = benchmark.signum() > 0
                    ? verified.divide(benchmark, 6, RoundingMode.HALF_UP).subtract(BigDecimal.ONE) : null;
            BigDecimal cost = purchased.divide(new BigDecimal("1000"), 4, RoundingMode.HALF_UP)
                    .multiply(eua).setScale(2, RoundingMode.HALF_UP);
            Long agencyId = body.get("agencyId") == null ? 2L : Long.valueOf(String.valueOf(body.get("agencyId")));
            String agencyName = null;
            try {
                agencyName = jdbc.queryForObject("SELECT name FROM sys_org WHERE id=?", String.class, agencyId);
            } catch (Exception e) {
                log.warn("CBAM 登记：核查机构名称读取失败，agencyId={}，使用默认名称", agencyId, e);
            }
            if (agencyName == null) agencyName = "第三方核查机构";
            Long seq = jdbc.queryForObject(
                    "SELECT COUNT(*) + 1 FROM cbam_verification_report WHERE report_no LIKE ?",
                    Long.class, "CBAM-VR-" + year + "-%");
            String reportNo = String.format("CBAM-VR-%d-%04d", year, seq);
            jdbc.update("INSERT INTO cbam_verification_report (report_no, org_id, report_type, agency_id, agency_name, "
                            + "verifier_name, product_list, verified_co2e, benchmark_co2e, exceed_rate, free_quota_pct, "
                            + "purchased_co2e, eua_price_eur, estimated_cost_eur, conclusion, review_by, review_time, "
                            + "review_comment, period_year, create_time, update_time, deleted) "
                            + "VALUES (?,?,?,?,?,?, JSON_OBJECT('cnCode', ?, 'productName', ?), ?,?,?,?,?,?,?,?,?, NOW(),?,?, NOW(), NOW(), 0)",
                    reportNo, orgId, "CBAM_INSTALLATION", agencyId, agencyName, "国家端登记",
                    cnCode, productName, verified, benchmark, exceed, free, purchased, eua, cost, conclusion,
                    SecurityUtils.current().getId(), "国家端登记核查报告（演示），视为已审核", year);
            Long reportId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("reportId", reportId);
            out.put("reportNo", reportNo);
            out.put("purchasedCo2e", purchased);
            out.put("estimatedCostEur", cost);
            out.put("msg", "核查报告已登记，可在待签发列表签发证书");
            return Result.ok(out);
        } catch (NumberFormatException e) {
            return Result.fail(400, "参数格式不正确：请检查企业、年度与排放量");
        }
    }

    /** 国家级签发证书 */
    @PostMapping("/issue")
    @Transactional
    public Result<Map<String, Object>> issue(@RequestBody Map<String, Object> body) {
        if (body.get("reportId") == null || String.valueOf(body.get("reportId")).isBlank()) {
            return Result.fail(400, "核查报告 reportId 必填");
        }
        Long reportId;
        try {
            reportId = Long.valueOf(String.valueOf(body.get("reportId")));
        } catch (NumberFormatException e) {
            return Result.fail(400, "核查报告 reportId 格式不正确");
        }
        Long currentUserId = SecurityUtils.current().getId();
        var rows = jdbc.queryForList(
                "SELECT * FROM cbam_verification_report WHERE id=? AND deleted=0 FOR UPDATE", reportId);
        if (rows.isEmpty()) return Result.fail(404, "核查报告不存在");
        Map<String, Object> r = rows.get(0);
        String conclusion = r.get("conclusion") == null ? "" : String.valueOf(r.get("conclusion"));
        if (!"PASS".equalsIgnoreCase(conclusion)) {
            return Result.fail(409, "核查报告结论为 " + conclusion + "，不能签发证书");
        }
        Long issued = jdbc.queryForObject(
                "SELECT COUNT(*) FROM cbam_certificate WHERE report_id=? AND deleted=0",
                Long.class, reportId);
        if (issued != null && issued > 0) {
            return Result.fail(409, "该核查报告已签发证书，不能重复签发");
        }
        // 证书编号：按 (年度, 企业) 序列表在事务内锁行分配，避免并发读到旧快照；cert_no 唯一键兜底
        String year = ((Number) r.get("period_year")).toString();
        Long orgId = ((Number) r.get("org_id")).longValue();
        jdbc.queryForObject("SELECT id FROM sys_org WHERE id=? FOR UPDATE", Long.class, orgId);
        String certNo = nextCertNo(year, orgId);
        String verifyCode = randomBase36(6);

        String cnCode = (String) body.get("cnCode");
        String productName = (String) body.get("productName");
        if (productName == null) productName = "CBAM 混合产品";
        Number purchased = (Number) r.get("purchased_co2e");
        if (purchased == null) purchased = 0;

        CbamCertificate c = new CbamCertificate();
        c.setCertNo(certNo);
        c.setOrgId(orgId);
        String orgName = (String) r.get("org_name");
        if (orgName == null || orgName.isBlank()) {
            try {
                orgName = jdbc.queryForObject("SELECT name FROM sys_org WHERE id=?", String.class, orgId);
            } catch (Exception e) {
                log.warn("CBAM 签发：企业名称读取失败，orgId={}，使用占位名称", orgId, e);
            }
        }
        c.setOrgName(orgName == null || orgName.isBlank() ? "org_" + orgId : orgName);
        c.setReportId(reportId);
        c.setCnCode(cnCode);
        c.setProductName(productName);
        c.setPeriodYear(((Number) r.get("period_year")).intValue());
        c.setVolumeCo2e(purchased.doubleValue());
        c.setEuaPriceEur(r.get("eua_price_eur") != null ? ((Number) r.get("eua_price_eur")).doubleValue() : null);
        c.setStatus("ISSUED");
        c.setIssueBy(currentUserId);
        c.setIssueTime(LocalDateTime.now());
        c.setVerifyCode(verifyCode);
        try {
            mapper.insert(c);
        } catch (DuplicateKeyException e) {
            // 序列分配正常情况下不会撞号；唯一键兜底时返回 409，避免 500
            log.warn("CBAM 证书编号冲突，certNo={} reportId={}", certNo, reportId, e);
            throw new BizException(409, "证书编号冲突，请刷新后重试");
        }

        // 签发即渲染证书文件（A4 可打印）→ sys_file 落库 → SHA-256 写哈希链
        Map<String, Object> doc = generateDocument(c);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("certNo", certNo);
        resp.put("verifyCode", verifyCode); // 仅在签发时返回，后续从 DB 取出脱敏
        resp.put("verifyHash", doc.get("sha256"));
        resp.put("fileId", doc.get("fileId"));
        resp.put("fileName", doc.get("fileName"));
        resp.put("sha256", doc.get("sha256"));
        resp.put("blockSeq", doc.get("blockSeq"));
        resp.put("msg", "证书签发成功，证书文件已落库并写入哈希链存证");
        return Result.ok(resp);
    }

    /** 证书文件生成/重取：已生成过则直接返回登记文件，否则渲染并落库 */
    @PostMapping("/{id}/document")
    @Transactional
    public Result<Map<String, Object>> document(@PathVariable Long id) {
        var rows = jdbc.queryForList("SELECT * FROM cbam_certificate WHERE id=? AND deleted=0", id);
        if (rows.isEmpty()) return Result.fail(404, "证书不存在");
        Map<String, Object> row = rows.get(0);
        Object fileIdObj = row.get("pdf_file_id");
        if (fileIdObj != null) {
            try {
                Map<String, Object> meta = files.find(Long.parseLong(fileIdObj.toString()));
                Map<String, Object> out = new LinkedHashMap<>();
                out.put("fileId", Long.parseLong(fileIdObj.toString()));
                out.put("fileName", meta.get("file_name"));
                out.put("sha256", meta.get("sha256"));
                out.put("cached", true);
                out.put("msg", "证书文件已存在，可直接下载");
                return Result.ok(out);
            } catch (Exception e) {
                // 登记文件丢失则重新渲染
                log.warn("CBAM 证书文件元数据读取失败，certId={} fileId={}，将重新渲染", id, fileIdObj, e);
            }
        }
        CbamCertificate c = mapper.selectById(id);
        if (c == null) return Result.fail(404, "证书不存在");
        return Result.ok(generateDocument(c));
    }

    /** 证书列表（按 org 过滤） */
    @GetMapping("/list")
    public Result<List<Map<String, Object>>> list(@RequestParam(required = false) Long orgId,
                                                  @RequestParam(required = false) Integer page,
                                                  @RequestParam(required = false) Integer size) {
        StringBuilder where = new StringBuilder(" WHERE c.deleted=0");
        List<Object> args = new ArrayList<>();
        if (orgId != null) { where.append(" AND c.org_id=?"); args.add(orgId); }
        String select = "SELECT c.id, c.cert_no, c.org_id, c.org_name, c.period_year, c.volume_co2e, "
                + "c.cn_code, c.product_name, c.status, c.issue_time, c.verify_hash "
                + "FROM cbam_certificate c";
        String order = " ORDER BY c.issue_time DESC";
        List<Object> dataArgs = new ArrayList<>(args);
        Long total = null;
        if (!PageQuery.requested(page, size)) {
            dataArgs.add(200);
            select += where + order + " LIMIT ?";
        } else {
            PageQuery pq = PageQuery.of(page, size);
            total = jdbc.queryForObject("SELECT COUNT(*) FROM cbam_certificate c" + where + "", Long.class, args.toArray());
            dataArgs.add(pq.size());
            dataArgs.add(pq.offset());
            select += where + order + " LIMIT ? OFFSET ?";
        }
        List<Map<String, Object>> rows = jdbc.queryForList(select, dataArgs.toArray());
        // verify_code 不返回（安全）
        for (Map<String, Object> r : rows) r.remove("verify_code");
        return total == null ? Result.ok(rows) : Result.okPage(rows, total);
    }

    /** 吊销：不存在 404，已吊销幂等 */
    @PostMapping("/{id}/revoke")
    public Result<Map<String, Object>> revoke(@PathVariable Long id,
                                              @RequestBody(required = false) Map<String, Object> body) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT status, deleted FROM cbam_certificate WHERE id=?", id);
        if (rows.isEmpty() || Integer.valueOf(1).equals(num(rows.get(0).get("deleted")))) {
            return Result.fail(404, "证书不存在");
        }
        if ("REVOKED".equals(String.valueOf(rows.get(0).get("status")))) {
            return Result.ok(Map.of("revoked", true, "already", true, "status", "REVOKED"));
        }
        Object reason = body == null ? null : body.get("reason");
        int updated = jdbc.update("UPDATE cbam_certificate SET status='REVOKED', revoke_by=?, revoke_time=NOW(), "
                        + "revoke_reason=?, update_time=NOW() WHERE id=? AND deleted=0 AND status<>'REVOKED'",
                SecurityUtils.current().getId(), reason == null ? "国家级吊销" : String.valueOf(reason), id);
        if (updated == 0) {
            return Result.fail(409, "证书状态已变化，请刷新后重试");
        }
        return Result.ok(Map.of("revoked", true, "already", false, "status", "REVOKED"));
    }

    private Integer num(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return value == null ? null : Integer.valueOf(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String randomBase36(int len) {
        StringBuilder sb = new StringBuilder();
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        for (int i = 0; i < len; i++) sb.append(chars.charAt(rand.nextInt(chars.length())));
        return sb.toString();
    }

    /**
     * 按 (年度, 企业) 分配证书流水号：
     *   1. 首次为 seq_key 建行时用历史 MAX(流水)+1 初始化，避免与已发证书撞号；
     *   2. SELECT ... FOR UPDATE 锁行取号并自增，保证并发下编号唯一且递增。
     */
    /**
     * 按 (年度, 企业) 分配证书流水号：
     *   1. 首次为 seq_key 建行时用历史 MAX(流水)+1 初始化，避免与已发证书撞号；
     *   2. SELECT ... FOR UPDATE 锁行取号并自增，保证并发下编号唯一且递增。
     * 注意：初始化用普通 SELECT + INSERT VALUES，不使用 INSERT ... SELECT，
     *       否则 RR 下两个事务会互相持有对方前缀区间的 gap lock 而进入死锁。
     */
    private String nextCertNo(String year, Long orgId) {
        String orgPad = String.format("%06d", orgId);
        String seqKey = year + "-" + orgPad;
        String prefix = "CBAM-" + year + "-" + orgPad + "-";
        // 先做无锁一致性读判断序列行是否存在；缺失时再初始化。
        // 不能对不存在的行直接 FOR UPDATE：RR 下会拿 gap lock，跨前缀并发插入互相等待甚至死锁。
        try {
            jdbc.queryForObject(
                    "SELECT next_seq FROM cbam_cert_sequence WHERE seq_key=?", Long.class, seqKey);
        } catch (EmptyResultDataAccessException absent) {
            Long init = jdbc.queryForObject(
                    "SELECT COALESCE(MAX(CAST(SUBSTRING_INDEX(cert_no,'-',-1) AS UNSIGNED)),0)+1 "
                            + "FROM cbam_certificate WHERE cert_no LIKE ?",
                    Long.class, prefix + "%");
            try {
                jdbc.update("INSERT INTO cbam_cert_sequence (seq_key, next_seq) VALUES (?, ?)",
                        seqKey, init == null ? 1L : init);
            } catch (DuplicateKeyException race) {
                // 另一事务刚建好序列行；下面加锁读最新值即可
            }
        }
        // 行一定存在，FOR UPDATE 只锁该行，不再持有 gap lock
        Long seq = jdbc.queryForObject(
                "SELECT next_seq FROM cbam_cert_sequence WHERE seq_key=? FOR UPDATE", Long.class, seqKey);
        if (seq == null || seq <= 0) {
            throw new BizException(500, "证书流水号分配失败");
        }
        jdbc.update("UPDATE cbam_cert_sequence SET next_seq = next_seq + 1 WHERE seq_key=?", seqKey);
        return prefix + String.format("%06d", seq);
    }

    /**
     * 渲染 A4 可打印证书 → sys_file 落库 → 回填 pdf_file_id → SHA-256 写哈希链。
     * 验真码随证书文件一并交付（证书实物本就需印验真码），列表接口仍保持脱敏。
     */
    private Map<String, Object> generateDocument(CbamCertificate c) {
        Long userId = SecurityUtils.userId();
        String html = renderCert(c);
        String fileName = c.getCertNo() + "_CBAM应购证书.html";
        byte[] bytes = FileService.utf8(html);
        var stored = files.store("CBAM_CERT", c.getId(), fileName, "html", bytes, c.getOrgId(), userId);
        c.setPdfFileId(stored.id());
        c.setVerifyHash(stored.sha256());
        jdbc.update("UPDATE cbam_certificate SET pdf_file_id=?, verify_hash=?, update_time=NOW() WHERE id=?",
                stored.id(), stored.sha256(), c.getId());
        var block = hashChain.append("CBAM_CERT", c.getId(), c.getCertNo(), Map.of(
                "certNo", c.getCertNo(), "orgId", c.getOrgId(), "orgName", c.getOrgName(),
                "periodYear", c.getPeriodYear(), "volumeCo2eKg", c.getVolumeCo2e(),
                "fileId", stored.id(), "fileName", fileName,
                "sha256", stored.sha256(), "verifyHash", stored.sha256()),
                userId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("fileId", stored.id());
        out.put("fileName", fileName);
        out.put("sha256", stored.sha256());
        out.put("size", stored.size());
        out.put("blockSeq", block.getBlockSeq());
        out.put("chainHash", block.getDataHash());
        out.put("msg", "证书文件已落库 sys_file 并写入哈希链；下载后可用浏览器「打印 → 另存为 PDF」归档");
        return out;
    }

    private String renderCert(CbamCertificate c) {
        String genTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        BigDecimal volumeT = BigDecimal.valueOf(c.getVolumeCo2e() == null ? 0 : c.getVolumeCo2e())
                .divide(BigDecimal.valueOf(1000), 4, RoundingMode.HALF_UP);
        String price = c.getEuaPriceEur() == null ? "—"
                : "€" + BigDecimal.valueOf(c.getEuaPriceEur()).setScale(2, RoundingMode.HALF_UP).toPlainString() + "/t";
        boolean revoked = "REVOKED".equals(c.getStatus());
        return """
                <!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
                <title>%1$s CBAM 应购证书</title>
                <style>
                  @page { size: A4; margin: 18mm; }
                  body { font-family: "Microsoft YaHei", "PingFang SC", sans-serif; color: #1a2433; font-size: 13px; line-height: 1.8; }
                  h1 { text-align: center; font-size: 24px; letter-spacing: 6px; margin: 0 0 4px; }
                  .sub { text-align: center; font-size: 11px; color: #66738a; letter-spacing: 3px; margin-bottom: 24px; }
                  .frame { border: 3px double #0b7a55; border-radius: 10px; padding: 26px 30px; }
                  .no { text-align: center; font-size: 17px; font-weight: 700; color: #0b7a55; margin-bottom: 16px; letter-spacing: 1px; }
                  table { width: 100%%; border-collapse: collapse; font-size: 13px; }
                  th, td { border: 1px solid #d7e0ec; padding: 8px 10px; }
                  th { background: #eef4fa; width: 32%%; text-align: left; }
                  .hash { font-family: Consolas, monospace; font-size: 11px; word-break: break-all; }
                  .code { font-family: Consolas, monospace; font-size: 15px; font-weight: 700; letter-spacing: 3px; color: #0b7a55; }
                  .foot { margin-top: 22px; font-size: 11px; color: #66738a; border-top: 1px solid #d7e0ec; padding-top: 10px; }
                  .revoke { color: #c0392b; font-weight: 700; }
                </style></head><body>
                <h1>CBAM 应购证书</h1>
                <div class="sub">EU CARBON BORDER ADJUSTMENT MECHANISM · CERTIFICATE OF PURCHASED VOLUME</div>
                <div class="frame">
                  <div class="no">证书编号：%1$s</div>
                  <table>
                    <tr><th>履约企业</th><td>%2$s（机构号 %3$d）</td></tr>
                    <tr><th>CN 海关编码</th><td>%4$s</td></tr>
                    <tr><th>产品名称</th><td>%5$s</td></tr>
                    <tr><th>覆盖年度</th><td>%6$d</td></tr>
                    <tr><th>应购可抵销量</th><td><b>%7$s tCO₂e</b>（%8$s kgCO₂e）</td></tr>
                    <tr><th>EUA 参考价</th><td>%9$s（签发时点参考，非交易依据）</td></tr>
                    <tr><th>签发时间</th><td>%10$s</td></tr>
                    <tr><th>签发方</th><td>黔能碳溯平台 · 国家级终审与发证中心</td></tr>
                    <tr><th>验真码</th><td><span class="code">%11$s</span>（凭证书编号 + 验真码核验）</td></tr>
                    <tr><th>证书状态</th><td class="%13$s">%12$s</td></tr>
                  </table>
                </div>
                <div class="foot">本证书由黔能碳溯平台按核查报告核查确认的超额隐含排放签发，仅用于平台内部履约与演示；
                文件 SHA-256 与区块号已写入 sys_hash_chain 存证，篡改任一字段验链必失败。
                签发编号 %1$s · 生成时间 %14$s · 机构号 %3$d。</div>
                </body></html>
                """.formatted(
                FileService.esc(c.getCertNo()), FileService.esc(c.getOrgName()), c.getOrgId(),
                FileService.esc(c.getCnCode() == null ? "—" : c.getCnCode()),
                FileService.esc(c.getProductName() == null ? "—" : c.getProductName()),
                c.getPeriodYear(), volumeT.toPlainString(),
                BigDecimal.valueOf(c.getVolumeCo2e() == null ? 0 : c.getVolumeCo2e()).stripTrailingZeros().toPlainString(),
                price,
                c.getIssueTime() == null ? genTime : c.getIssueTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")),
                FileService.esc(c.getVerifyCode() == null ? "—" : c.getVerifyCode()),
                revoked ? "已吊销" : "已签发", revoked ? "revoke" : "",
                genTime);
    }
}
