package com.qnct.controller.enterprise;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.entity.EntActivityData;
import com.qnct.mapper.EntActivityDataMapper;
import com.qnct.security.SecurityUtils;
import com.qnct.service.FileService;
import com.qnct.service.HashChainService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.PreparedStatement;
import java.sql.Statement;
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
        Long orgId = SecurityUtils.orgId();
        return Result.ok(jdbc.queryForList("""
                SELECT p.id, p.package_no AS no, p.name, p.package_type AS packageType,
                       p.standard, p.period, p.status, p.hash_value AS hash,
                       p.package_file_id AS fileId, f.file_path AS file,
                       COALESCE(f.file_size, 0) AS size,
                       (SELECT COUNT(*) FROM data_package_item i
                        WHERE i.package_id = p.id AND i.include_flag = 1) AS `rows`,
                       p.create_time AS createTime
                FROM data_package p
                LEFT JOIN sys_file f ON f.id = p.package_file_id AND f.deleted = 0
                WHERE p.org_id = ? AND p.deleted = 0
                ORDER BY p.create_time DESC, p.id DESC
                LIMIT 60
                """, orgId));
    }

    /** 导出数据包：真实拼装 CSV（Excel 可直接打开）→ sys_file 落库 → 哈希链存证 → data_package 记录 */
    @PostMapping("/export")
    @Transactional(rollbackFor = Exception.class)
    public Result<Map<String, Object>> export(@RequestBody Map<String, Object> req) {
        Long orgId = SecurityUtils.orgId();
        var login = SecurityUtils.current();
        String orgName = login.getOrgName() == null || login.getOrgName().isBlank()
                ? login.getUsername() : login.getOrgName();
        String period = String.valueOf(req.getOrDefault("period", "2026-10")).trim();
        if (!period.matches("\\d{4}-(0[1-9]|1[0-2])") && !period.matches("\\d{4}-Q[1-4]")) {
            return Result.fail(400, "核算期格式应为 YYYY-MM 或 YYYY-Q1~Q4");
        }
        String tpl = String.valueOf(req.getOrDefault("tpl", "cbam"));
        String standard = switch (tpl) {
            case "iso" -> "ISO 14067 产品碳足迹";
            case "aeo" -> "海关 AEO 绿色通道";
            default -> "CBAM 过渡期报告条例 (EU) 2023/1773";
        };

        // 幂等：同企业 + 核算期 + 包类型已有可接收数据包时直接回显，不再重复生成文件/链块
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT p.id, p.package_no, p.hash_value AS hash, p.package_file_id AS fileId,
                       f.file_path AS file, f.file_name AS name, f.sha256, f.file_size AS size,
                       (SELECT COUNT(*) FROM data_package_item i
                        WHERE i.package_id = p.id AND i.include_flag = 1) AS items,
                       (SELECT MAX(h.block_seq) FROM sys_hash_chain h
                        WHERE h.biz_type = 'PACKAGE' AND h.biz_no = CONCAT('CBAM-', p.period)) AS blockSeq
                FROM data_package p
                LEFT JOIN sys_file f ON f.id = p.package_file_id AND f.deleted = 0
                WHERE p.org_id=? AND p.period=? AND p.package_type=? AND p.deleted=0
                  AND p.status IN ('SUBMITTED','BUILT','REVIEWING','RETURNED','PASSED')
                ORDER BY p.create_time DESC, p.id DESC LIMIT 1
                """, orgId, period, tpl.toUpperCase());
        if (!existing.isEmpty()) {
            Map<String, Object> row = existing.get(0);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("packageId", row.get("id"));
            m.put("no", row.get("package_no"));
            m.put("fileId", row.get("fileId"));
            m.put("file", row.get("file"));
            m.put("name", row.get("name"));
            m.put("sha256", row.get("sha256"));
            m.put("size", row.get("size"));
            m.put("rows", row.get("items"));
            m.put("items", row.get("items"));
            m.put("hash", row.get("hash"));
            if (row.get("blockSeq") != null) {
                m.put("blockSeq", row.get("blockSeq"));
            }
            m.put("reused", true);
            return Result.ok(m);
        }

        List<EntActivityData> rows = activityMapper.selectList(new LambdaQueryWrapper<EntActivityData>()
                .eq(EntActivityData::getOrgId, orgId)).stream()
                .filter(r -> matchPeriod(r.getPeriod(), period)).toList();
        if (rows.isEmpty()) {
            return Result.fail(400, "该核算期没有可导出的活动数据");
        }
        List<Long> productIds = rows.stream().map(EntActivityData::getProductId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        Long packageProductId = productIds.size() == 1 ? productIds.get(0) : null;

        String csv = buildCsv(orgName, period, standard, rows);
        String fileName = "CBAM-" + period + "-" + orgName + ".csv";
        byte[] bytes = FileService.utf8(csv);
        var stored = files.store("PACKAGE", null, fileName, "csv", bytes, orgId, SecurityUtils.userId());

        var block = hashChain.append("PACKAGE", orgId, "CBAM-" + period, Map.of(
                "fileName", fileName, "sha256", stored.sha256(), "size", stored.size(),
                "rows", rows.size(), "standard", standard), SecurityUtils.userId());

        long pkgId;
        String no = "PKG-" + tpl.toUpperCase() + "-" + period + "-"
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS"));
        String insert = "INSERT INTO data_package (package_no,org_id,product_id,name,package_type,target_region,standard,period,"
                + "package_file_id,encrypt_flag,hash_value,status,submit_time,create_by) "
                + "VALUES (?,?,?,?,?,'欧盟',?,?,?,1,?,'SUBMITTED',NOW(),?)";
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(insert, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, no);
            ps.setLong(2, orgId);
            ps.setObject(3, packageProductId);
            ps.setString(4, fileName);
            ps.setString(5, tpl.toUpperCase());
            ps.setString(6, standard);
            ps.setString(7, period);
            ps.setLong(8, stored.id());
            ps.setString(9, stored.sha256());
            ps.setLong(10, SecurityUtils.userId());
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null || key.longValue() <= 0) {
            throw new BizException("数据包登记失败：未获取数据包ID");
        }
        pkgId = key.longValue();

        // 明细逐条落库，机构端 item_count 与接收校验都依赖 data_package_item
        for (EntActivityData row : rows) {
            jdbc.update("INSERT INTO data_package_item "
                            + "(package_id,item_type,item_name,ref_type,ref_id,include_flag) "
                            + "VALUES (?,?,?,?,?,1)",
                    pkgId, "ACTIVITY", row.getActivityName(), "ent_activity_data", row.getId());
        }

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fileId", stored.id());
        m.put("file", stored.path());
        m.put("name", fileName);
        m.put("sha256", stored.sha256());
        m.put("size", stored.size());
        m.put("rows", rows.size());
        m.put("items", rows.size());
        m.put("packageId", pkgId);
        m.put("reused", false);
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

    static String escCsv(Object v) {
        if (v == null) {
            return "";
        }
        String s = String.valueOf(v);
        // 防 CSV 公式注入：Excel 会将 = + - @ 及制表符/回车开头的单元格当作公式或外部引用执行
        if (!s.isEmpty() && isCsvFormulaLead(s.charAt(0))) {
            s = "'" + s;
        }
        return s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")
                ? "\"" + s.replace("\"", "\"\"") + "\""
                : s;
    }

    private static boolean isCsvFormulaLead(char c) {
        return c == '=' || c == '+' || c == '-' || c == '@' || c == '\t' || c == '\r';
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
