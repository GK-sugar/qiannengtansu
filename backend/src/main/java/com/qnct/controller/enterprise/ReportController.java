package com.qnct.controller.enterprise;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.qnct.common.PageQuery;
import com.qnct.common.Result;
import com.qnct.dto.ReportDownloadRequest;
import com.qnct.entity.CarbonReport;
import com.qnct.entity.EntActivityData;
import com.qnct.mapper.CarbonReportMapper;
import com.qnct.mapper.EntActivityDataMapper;
import com.qnct.security.SecurityUtils;
import com.qnct.service.FileService;
import com.qnct.service.HashChainService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 企业端 · 一键核算报告（ECharts 图表数据 + 月度趋势）
 * 总量/范围占比/趋势/排放源排名由 ent_activity_data 实时聚合；
 * 碳强度取 carbon_report 归档值，无归档数据时留空。
 */
@RestController
@RequestMapping("/api/v1/enterprise/report")
public class ReportController {

    private final EntActivityDataMapper activityMapper;
    private final CarbonReportMapper reportMapper;
    private final FileService files;
    private final HashChainService hashChain;
    private final JdbcTemplate jdbc;

    public ReportController(EntActivityDataMapper activityMapper, CarbonReportMapper reportMapper,
                            FileService files, HashChainService hashChain, JdbcTemplate jdbc) {
        this.activityMapper = activityMapper;
        this.reportMapper = reportMapper;
        this.files = files;
        this.hashChain = hashChain;
        this.jdbc = jdbc;
    }

    @GetMapping("/{period}")
    public Result<Map<String, Object>> report(@PathVariable String period,
                                              @RequestParam(required = false) Long productId) {
        Long orgId = SecurityUtils.orgId();
        var login = SecurityUtils.current();
        String orgName = login.getOrgName();
        List<EntActivityData> all = activityMapper.selectList(new LambdaQueryWrapper<EntActivityData>()
                .eq(EntActivityData::getOrgId, orgId));
        List<EntActivityData> scoped = productId == null ? all : all.stream()
                .filter(r -> productId.equals(r.getProductId()))
                .toList();
        List<EntActivityData> rows = scoped.stream()
                .filter(r -> period.equals(r.getPeriod()))
                .toList();
        return Result.ok(build(period, orgName, orgId, productId, rows, scoped));
    }

    /** 本企业报告归档列表（证据链等页面选择业务对象用；字面量优先于 /{period}） */
    @GetMapping("/list")
    public Result<List<Map<String, Object>>> list(@RequestParam(required = false) Integer page,
                                                  @RequestParam(required = false) Integer size) {
        Long orgId = SecurityUtils.orgId();
        if (!PageQuery.requested(page, size)) {
            return Result.ok(jdbc.queryForList(
                    "SELECT id, report_no, report_name, period, total_co2e, status, generate_time "
                            + "FROM carbon_report WHERE org_id=? AND deleted=0 ORDER BY id DESC LIMIT 100",
                    orgId));
        }
        PageQuery pq = PageQuery.of(page, size);
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM carbon_report WHERE org_id=? AND deleted=0", Long.class, orgId);
        return Result.okPage(jdbc.queryForList(
                "SELECT id, report_no, report_name, period, total_co2e, status, generate_time "
                        + "FROM carbon_report WHERE org_id=? AND deleted=0 ORDER BY id DESC LIMIT ? OFFSET ?",
                orgId, pq.size(), pq.offset()), total == null ? 0 : total);
    }

    private Map<String, Object> build(String period, String orgName, Long orgId, Long productId,
                                      List<EntActivityData> rows, List<EntActivityData> all) {
        BigDecimal totalKg = sum(rows);
        BigDecimal s1 = sum(rows.stream().filter(r -> "1".equals(r.getScope())).toList());
        BigDecimal s2 = sum(rows.stream().filter(r -> "2".equals(r.getScope())).toList());
        BigDecimal s3 = sum(rows.stream().filter(r -> "3".equals(r.getScope())).toList());

        Map<String, BigDecimal> byPeriod = new TreeMap<>();
        for (EntActivityData r : all) {
            if (r.getPeriod() == null) {
                continue;
            }
            byPeriod.merge(r.getPeriod(), nz(r.getEmissionCo2e()), BigDecimal::add);
        }
        List<Map<String, Object>> trend = new ArrayList<>();
        List<String> periods = new ArrayList<>(byPeriod.keySet());
        int from = Math.max(0, periods.size() - 6);
        for (String p : periods.subList(from, periods.size())) {
            trend.add(Map.of("month", p, "value", t(byPeriod.get(p))));
        }

        Map<String, BigDecimal> bySource = new LinkedHashMap<>();
        for (EntActivityData r : rows) {
            bySource.merge(r.getActivityName() == null ? "其他" : r.getActivityName(), nz(r.getEmissionCo2e()), BigDecimal::add);
        }
        List<Map<String, Object>> rank = bySource.entrySet().stream()
                .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                .limit(5)
                .map(e -> Map.<String, Object>of("source", e.getKey(), "value", t(e.getValue())))
                .toList();

        List<Map<String, Object>> pie = new ArrayList<>();
        addPie(pie, "范围一 · 化石燃料", s1);
        addPie(pie, "范围二 · 外购电力", s2);
        addPie(pie, "范围三 · 运输", s3);

        BigDecimal intensity = intensity(orgId, productId, period);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("period", period);
        m.put("title", orgName + " " + period + " 碳排放核算报告");
        m.put("total", t(totalKg));
        m.put("scope1", t(s1));
        m.put("scope2", t(s2));
        m.put("scope3", t(s3));
        m.put("intensity", intensity);
        m.put("pie", pie);
        m.put("trend", trend);
        m.put("rank", rank);
        m.put("source", "DB");
        m.put("recordCount", rows.size());
        m.put("note", "按 ent_activity_data 活动数据实时聚合（kgCO2e → tCO2e），碳强度取 carbon_report 归档值");
        return m;
    }

    private BigDecimal intensity(Long orgId, Long productId, String period) {
        CarbonReport r = reportMapper.selectOne(new LambdaQueryWrapper<CarbonReport>()
                .eq(CarbonReport::getOrgId, orgId)
                .eq(productId != null, CarbonReport::getProductId, productId)
                .eq(CarbonReport::getPeriod, period)
                .isNotNull(CarbonReport::getIntensity)
                .orderByDesc(CarbonReport::getCreateTime)
                .last("limit 1"));
        return r == null ? null : r.getIntensity();
    }

    private void addPie(List<Map<String, Object>> pie, String name, BigDecimal kg) {
        if (kg.compareTo(BigDecimal.ZERO) > 0) {
            pie.add(Map.of("name", name, "value", t(kg)));
        }
    }

    private static BigDecimal sum(List<EntActivityData> rows) {
        BigDecimal s = BigDecimal.ZERO;
        for (EntActivityData r : rows) {
            s = s.add(nz(r.getEmissionCo2e()));
        }
        return s;
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    /** kgCO2e → tCO2e，保留两位 */
    private static double t(BigDecimal kg) {
        return kg.divide(new BigDecimal("1000"), 2, RoundingMode.HALF_UP).doubleValue();
    }

    /**
     * 下载核算报告：服务端渲染 A4 可打印 HTML → 存 sys_file（本地/OSS）→
     * SHA-256 写哈希链（F10）→ 按 (org_id, product_id, period) 幂等归档 carbon_report。
     */
    @PostMapping("/download")
    @Transactional
    public Result<Map<String, Object>> download(@RequestBody ReportDownloadRequest req) {
        String period = req == null || req.period() == null ? "" : req.period().trim();
        if (period.isEmpty()) {
            return Result.fail(400, "核算期 period 必填");
        }
        Long productId = req.productId();
        if (productId == null) {
            return Result.fail(400, "产品 productId 必填");
        }
        BigDecimal output = req.output();
        if (output == null || output.compareTo(BigDecimal.ZERO) <= 0) {
            return Result.fail(400, "产品产量 output 必须大于 0");
        }
        String outputUnit = req.outputUnit() == null || req.outputUnit().isBlank()
                ? "t" : req.outputUnit().trim();

        Long orgId = SecurityUtils.orgId();
        var login = SecurityUtils.current();
        String orgName = login.getOrgName() == null || login.getOrgName().isBlank()
                ? login.getUsername() : login.getOrgName();

        List<Map<String, Object>> products = jdbc.queryForList(
                "SELECT id, product_name, function_unit FROM ent_product "
                        + "WHERE id=? AND org_id=? AND deleted=0",
                productId, orgId);
        if (products.isEmpty()) {
            return Result.fail(400, "产品不存在或不属于当前企业");
        }
        String productName = products.get(0).get("product_name") == null
                ? "未命名产品" : String.valueOf(products.get(0).get("product_name"));

        List<EntActivityData> rows = activityMapper.selectList(new LambdaQueryWrapper<EntActivityData>()
                .eq(EntActivityData::getOrgId, orgId)).stream()
                .filter(r -> period.equals(r.getPeriod()) && productId.equals(r.getProductId()))
                .toList();
        if (rows.isEmpty()) {
            List<Map<String, Object>> available = jdbc.queryForList(
                    "SELECT DISTINCT p.id, p.product_name FROM ent_activity_data a "
                            + "JOIN ent_product p ON p.id=a.product_id AND p.deleted=0 "
                            + "WHERE a.org_id=? AND a.period=? AND a.deleted=0 ORDER BY p.id LIMIT 10",
                    orgId, period);
            if (available.isEmpty()) {
                return Result.fail(400, "当前核算期没有可用于生成报告的活动数据");
            }
            String names = available.stream().map(r -> String.valueOf(r.get("product_name")))
                    .collect(java.util.stream.Collectors.joining("、"));
            return Result.fail(400, "当前产品在核算期 " + period + " 没有活动数据，可选产品：" + names);
        }

        BigDecimal totalKg = sum(rows);
        BigDecimal intensity = totalKg.divide(output, 6, RoundingMode.HALF_UP);

        String html = renderReport(period, orgName, productName, outputUnit, intensity, orgId, rows);
        String fileName = orgName + "_" + productName + "_" + period + "_碳排放核算报告.html";
        byte[] bytes = FileService.utf8(html);
        var stored = files.store("REPORT_FILE", null, fileName, "html", bytes, orgId, SecurityUtils.userId());

        var block = hashChain.append("REPORT", orgId, "QR-" + period + "-P" + productId, Map.of(
                "period", period, "orgId", orgId, "orgName", orgName,
                "productId", productId, "productName", productName,
                "fileId", stored.id(), "fileName", fileName,
                "sha256", stored.sha256(), "size", stored.size(),
                "rows", rows.size()), SecurityUtils.userId());

        archiveReport(orgId, productId, period, orgName, productName, totalKg, intensity,
                stored.id(), stored.sha256());

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fileId", stored.id());
        m.put("file", stored.path());
        m.put("name", fileName);
        m.put("sha256", stored.sha256());
        m.put("size", stored.size());
        m.put("rows", rows.size());
        m.put("productId", productId);
        m.put("productName", productName);
        m.put("intensity", intensity);
        m.put("blockSeq", block.getBlockSeq());
        m.put("chainHash", block.getDataHash());
        m.put("note", "报告文件已落库 sys_file 并写入哈希链；下载后可用浏览器「打印 → 另存为 PDF」归档");
        return Result.ok(m);
    }

    /**
     * carbon_report 归档：唯一键 (org_id, product_id, period) 保证同企业同产品同期只保留一条；
     * 命中软删除记录时同时恢复 deleted=0。
     */
    private void archiveReport(Long orgId, Long productId, String period, String orgName,
                               String productName, BigDecimal totalKg, BigDecimal intensity,
                               long fileId, String sha) {
        String no = "QR-" + period + "-P" + productId + "-"
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        String reportName = orgName + " " + productName + " " + period + " 碳排放核算报告";
        jdbc.update("""
                INSERT INTO carbon_report
                  (report_no,org_id,task_id,product_id,report_name,report_type,period,
                   total_co2e,intensity,report_file_id,status,hash_value,generate_time,create_by)
                VALUES (?,?,NULL,?,?,'CARBON_FOOTPRINT',?,?,?,?,'PUBLISHED',?,NOW(),?)
                AS new
                ON DUPLICATE KEY UPDATE
                  report_file_id=new.report_file_id,
                  hash_value=new.hash_value,
                  status='PUBLISHED',
                  total_co2e=new.total_co2e,
                  intensity=new.intensity,
                  report_name=new.report_name,
                  generate_time=NOW(),
                  deleted=0
                """,
                no, orgId, productId, reportName, period,
                totalKg, intensity, fileId, sha, SecurityUtils.userId());
    }

    private String renderReport(String period, String orgName, String productName, String outputUnit,
                                BigDecimal intensity, Long orgId, List<EntActivityData> rows) {
        BigDecimal total = sum(rows);
        BigDecimal s1 = rows.stream().filter(r -> "1".equals(r.getScope())).map(this::nz).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal s2 = rows.stream().filter(r -> "2".equals(r.getScope())).map(this::nz).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal s3 = rows.stream().filter(r -> "3".equals(r.getScope())).map(this::nz).reduce(BigDecimal.ZERO, BigDecimal::add);
        String intensityText = intensity.setScale(2, RoundingMode.HALF_UP).toPlainString()
                + " kgCO₂e/" + FileService.esc(outputUnit);
        StringBuilder detail = new StringBuilder();
        for (EntActivityData r : rows) {
            detail.append("<tr><td>范围").append(FileService.esc(r.getScope())).append("</td><td>")
                    .append(FileService.esc(r.getActivityName())).append("</td><td class=\"num\">")
                    .append(r.getQuantity() == null ? "-" : r.getQuantity().toPlainString()).append("</td><td>")
                    .append(FileService.esc(r.getUnit())).append("</td><td class=\"num\">")
                    .append(r.getFactorValue() == null ? "-" : r.getFactorValue().toPlainString()).append("</td><td class=\"num\">")
                    .append(r.getGwp() == null ? "-" : r.getGwp().toPlainString()).append("</td><td class=\"num\">")
                    .append(nz(r.getEmissionCo2e()).toPlainString()).append("</td></tr>");
        }
        String genTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        return """
                <!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
                <title>%11$s %2$s 碳排放核算报告</title>
                <style>
                  @page { size: A4; margin: 18mm; }
                  body { font-family: "Microsoft YaHei", "PingFang SC", sans-serif; color: #1a2433; font-size: 13px; line-height: 1.8; }
                  h1 { text-align: center; font-size: 22px; margin: 0 0 4px; }
                  .sub { text-align: center; font-size: 11px; color: #66738a; letter-spacing: 2px; margin-bottom: 22px; }
                  .meta { display: flex; flex-wrap: wrap; gap: 6px 26px; font-size: 12px; color: #3d4a60; border-bottom: 2px solid #0f2744; padding-bottom: 10px; margin-bottom: 16px; }
                  .cards { display: flex; gap: 10px; margin-bottom: 16px; }
                  .card { flex: 1; border: 1px solid #d7e0ec; border-radius: 8px; padding: 10px 12px; }
                  .card b { display: block; font-size: 18px; color: #0b7a55; }
                  table { width: 100%%; border-collapse: collapse; font-size: 12px; }
                  th, td { border: 1px solid #d7e0ec; padding: 6px 8px; }
                  th { background: #eef4fa; }
                  td.num { text-align: right; font-variant-numeric: tabular-nums; }
                  .foot { margin-top: 30px; font-size: 11px; color: #66738a; border-top: 1px solid #d7e0ec; padding-top: 10px; }
                </style></head><body>
                <h1>%11$s %2$s 碳排放核算报告</h1>
                <div class="sub">QIANNENG CARBON TRACE · 一键核算 · 哈希链存证</div>
                <div class="meta"><span>企业：%1$s</span><span>产品：%11$s</span><span>核算期：%2$s</span><span>生成时间：%3$s</span><span>记录数：%4$d 条</span></div>
                <div class="cards">
                  <div class="card">排放总量<b>%5$.2f tCO₂e</b></div>
                  <div class="card">碳强度<b>%12$s</b></div>
                  <div class="card">范围一<b>%6$.2f t</b></div>
                  <div class="card">范围二<b>%7$.2f t</b></div>
                  <div class="card">范围三<b>%8$.2f t</b></div>
                </div>
                <table><thead><tr><th>范围</th><th>排放源</th><th>活动数据(AD)</th><th>单位</th><th>排放因子(EF)</th><th>GWP</th><th>排放量(kgCO₂e)</th></tr></thead>
                <tbody>%9$s</tbody></table>
                <div class="foot">本报告由黔能碳溯平台按 ent_activity_data 实时聚合生成（kgCO₂e → tCO₂e）；
                文件 SHA-256 与区块号已写入 sys_hash_chain 存证，可在「审计中心 / 验真页」复核。机构号：%10$d。</div>
                </body></html>
                """.formatted(FileService.esc(orgName), FileService.esc(period), genTime, rows.size(),
                t(total), t(s1), t(s2), t(s3), detail, orgId, FileService.esc(productName), intensityText);
    }

    private BigDecimal nz(EntActivityData r) {
        return nz(r.getEmissionCo2e());
    }
}
