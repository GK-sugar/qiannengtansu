package com.qnct.controller.enterprise;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.qnct.common.Result;
import com.qnct.entity.EntActivityData;
import com.qnct.mapper.EntActivityDataMapper;
import com.qnct.security.SecurityUtils;
import com.qnct.service.FileService;
import com.qnct.service.HashChainService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 企业端 · 出海合规数据包（CBAM 模板拼装 + 真实文件落库 + 上链存证）
 * 文件统一落 sys_file，记录 data_package；下载走 /api/v1/files/{id}/download。
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/enterprise/package")
public class PackageController {

    private final HashChainService hashChain;
    private final FileService files;
    private final JdbcTemplate jdbc;
    private final EntActivityDataMapper activityMapper;

    public PackageController(HashChainService hashChain, FileService files,
                             JdbcTemplate jdbc, EntActivityDataMapper activityMapper) {
        this.hashChain = hashChain;
        this.files = files;
        this.jdbc = jdbc;
        this.activityMapper = activityMapper;
    }

    /** 历史数据包：data_package + sys_file 实时查询 */
    @GetMapping("/list")
    public Result<List<Map<String, Object>>> list() {
        Long orgId = SecurityUtils.orgId(1001L);
        try {
            List<Map<String, Object>> rows = jdbc.queryForList("""
                    SELECT p.id, p.package_no AS no, p.name, p.period, p.standard, p.status,
                           p.hash_value AS hash, p.package_file_id AS fileId, p.create_time AS time,
                           COALESCE(f.file_size, 0) AS size
                    FROM data_package p
                    LEFT JOIN sys_file f ON f.id = p.package_file_id AND f.deleted = 0
                    WHERE p.org_id = ? AND p.deleted = 0
                    ORDER BY p.create_time DESC LIMIT 20
                    """, orgId);
            List<Map<String, Object>> out = new ArrayList<>();
            for (Map<String, Object> r : rows) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", r.get("id"));
                m.put("no", r.get("no"));
                m.put("name", r.get("name"));
                m.put("period", r.get("period"));
                m.put("standard", r.get("standard"));
                m.put("status", r.get("status"));
                m.put("hash", abbrev(r.get("hash")));
                m.put("fileId", r.get("fileId"));
                m.put("size", humanSize(r.get("size")));
                m.put("time", String.valueOf(r.get("time")));
                out.add(m);
            }
            return Result.ok(out);
        } catch (Exception ignored) {
        }
        return Result.ok(List.of());
    }

    /** 导出数据包：真实拼装 CSV（Excel 可直接打开）→ sys_file 落库 → 哈希链存证 → data_package 记录 */
    @PostMapping("/export")
    public Result<Map<String, Object>> export(@RequestBody Map<String, Object> req) {
        Long orgId = SecurityUtils.orgId(1001L);
        var login = SecurityUtils.current();
        String orgName = login != null && login.getOrgName() != null ? login.getOrgName() : "贵州黔能矿业";
        String period = String.valueOf(req.getOrDefault("period", "2026-10"));
        String tpl = String.valueOf(req.getOrDefault("tpl", "cbam"));
        String standard = switch (tpl) {
            case "iso" -> "ISO 14067 产品碳足迹";
            case "aeo" -> "海关 AEO 绿色通道";
            default -> "CBAM 过渡期报告条例 (EU) 2023/1773";
        };

        List<EntActivityData> rows = List.of();
        try {
            rows = activityMapper.selectList(new LambdaQueryWrapper<EntActivityData>()
                    .eq(EntActivityData::getOrgId, orgId)).stream()
                    .filter(r -> matchPeriod(r.getPeriod(), period)).toList();
        } catch (Exception ignored) {
        }

        String csv = buildCsv(orgName, period, standard, rows);
        String fileName = "CBAM-" + period + "-" + orgName + ".csv";
        byte[] bytes = FileService.utf8(csv);
        var stored = files.store("PACKAGE", null, fileName, "csv", bytes, orgId, SecurityUtils.userId(1L));

        var block = hashChain.append("PACKAGE", orgId, "CBAM-" + period, Map.of(
                "fileName", fileName, "sha256", stored.sha256(), "size", stored.size(),
                "rows", rows.size(), "standard", standard), SecurityUtils.userId(1L));

        long pkgId = 0;
        try {
            String no = "PKG-" + tpl.toUpperCase() + "-" + period + "-"
                    + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS"));
            jdbc.update("INSERT INTO data_package (package_no,org_id,name,package_type,target_region,standard,period,"
                            + "package_file_id,encrypt_flag,hash_value,status,submit_time,create_by) "
                            + "VALUES (?,?,?,?,'欧盟',?,?,?,1,?,'SUBMITTED',NOW(),?)",
                    no, orgId, fileName, tpl.toUpperCase(), standard, period,
                    stored.id(), stored.sha256(), SecurityUtils.userId(1L));
            Long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
            pkgId = id == null ? 0 : id;
        } catch (Exception e) {
            log.warn("data_package 落库失败: {}", e.getMessage());
        }

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fileId", stored.id());
        m.put("file", stored.path());
        m.put("name", fileName);
        m.put("sha256", stored.sha256());
        m.put("size", stored.size());
        m.put("rows", rows.size());
        m.put("packageId", pkgId);
        m.put("blockSeq", block.getBlockSeq());
        m.put("hash", block.getDataHash());
        return Result.ok(m);
    }

    /** 核算期匹配：月度精确；季度（2026-Q3）覆盖该季三个月 */
    private static boolean matchPeriod(String rowPeriod, String want) {
        if (rowPeriod == null || want == null) {
            return false;
        }
        if (rowPeriod.equals(want)) {
            return true;
        }
        if (want.matches("\\d{4}-Q[1-4]")) {
            int year = Integer.parseInt(want.substring(0, 4));
            int q = want.charAt(5) - '0';
            int month = Integer.parseInt(rowPeriod.substring(5, 7));
            return rowPeriod.startsWith(String.valueOf(year)) && (month - 1) / 3 + 1 == q;
        }
        return false;
    }

    private String buildCsv(String orgName, String period, String standard, List<EntActivityData> rows) {
        StringBuilder sb = new StringBuilder("﻿");
        sb.append("出海合规数据包,,,\n");
        sb.append("企业,").append(escCsv(orgName)).append(",核算期,").append(escCsv(period)).append('\n');
        sb.append("适用标准,").append(escCsv(standard)).append(",生成时间,")
                .append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))).append("\n\n");
        sb.append("范围,排放源,活动数据(AD),单位,排放因子(EF),GWP,排放量(kgCO2e),数据来源\n");
        BigDecimal total = BigDecimal.ZERO;
        for (EntActivityData r : rows) {
            BigDecimal e = r.getEmissionCo2e() == null ? BigDecimal.ZERO : r.getEmissionCo2e();
            total = total.add(e);
            sb.append("范围").append(nvl(r.getScope())).append(',')
                    .append(escCsv(r.getActivityName())).append(',')
                    .append(r.getQuantity() == null ? "" : r.getQuantity().toPlainString()).append(',')
                    .append(escCsv(r.getUnit())).append(',')
                    .append(r.getFactorValue() == null ? "" : r.getFactorValue().toPlainString()).append(',')
                    .append(r.getGwp() == null ? "" : r.getGwp().toPlainString()).append(',')
                    .append(e.toPlainString()).append(',')
                    .append(escCsv(r.getDataSource())).append('\n');
        }
        sb.append("\n合计,,, , , ,")
                .append(total.divide(new BigDecimal("1000"), 2, RoundingMode.HALF_UP).toPlainString())
                .append(" tCO2e,\n");
        sb.append("说明,,, , , ,CSV 可直接用 Excel 打开；文件 SHA-256 已写入哈希链存证,\n");
        return sb.toString();
    }

    private static String escCsv(Object v) {
        if (v == null) {
            return "";
        }
        String s = String.valueOf(v);
        return s.contains(",") || s.contains("\"") ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }

    private static String abbrev(Object hash) {
        if (hash == null) {
            return "";
        }
        String s = String.valueOf(hash);
        return s.length() > 16 ? s.substring(0, 12) + "…" + s.substring(s.length() - 4) : s;
    }

    private static String humanSize(Object size) {
        long b = size instanceof Number n ? n.longValue() : 0;
        if (b <= 0) {
            return "-";
        }
        return b < 1024 * 1024 ? Math.max(1, b / 1024) + "KB" : (b * 10 / 1024 / 1024) / 10.0 + "MB";
    }
}
