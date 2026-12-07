package com.qnct.controller.enterprise;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.entity.CarbonPassport;
import com.qnct.mapper.CarbonPassportMapper;
import com.qnct.security.SecurityUtils;
import com.qnct.service.PassportService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 企业端 · 护照申请与状态追踪（状态机：填报→省审→机构复核→国家发证）
 */
@RestController
@RequestMapping("/api/v1/enterprise/passport")
public class PassportController {

    private final CarbonPassportMapper passportMapper;
    private final PassportService passportService;
    private final JdbcTemplate jdbc;

    public PassportController(CarbonPassportMapper passportMapper, PassportService passportService,
                              JdbcTemplate jdbc) {
        this.passportMapper = passportMapper;
        this.passportService = passportService;
        this.jdbc = jdbc;
    }

    /** 从有效登录身份取当前企业 orgId；缺失时失败关闭。 */
    private Long currentOrgId() {
        return SecurityUtils.orgId();
    }

    @GetMapping("/applications")
    public Result<List<Map<String, Object>>> applications() {
        Long orgId = currentOrgId();
        List<Map<String, Object>> applications = jdbc.queryForList("""
                SELECT a.id AS applicationId, a.application_no AS no,
                       COALESCE(p.product_name, cp.product_name, a.product_name) AS product,
                       COALESCE(cp.standard, a.standard, a.apply_type) AS standard,
                       COALESCE(cp.status, a.status) AS status,
                       COALESCE(cp.issue_time, a.issued_time, a.submit_time, a.create_time) AS applyTime,
                       cp.passport_no AS passportNo, cp.intensity, cp.total_co2e AS totalCo2e,
                       cp.verify_token AS verifyToken, cp.signer_name AS signerName,
                       cp.id AS passportId, pkg.period AS period,
                       a.data_package_id AS dataPackageId,
                       CASE WHEN pkg.package_file_id IS NULL THEN 0 ELSE 1 END AS packageHasFile,
                       pkg.package_file_id AS packageFileId,
                       pf.file_name AS packageFileName, pf.sha256 AS packageFileSha,
                       pf.file_size AS packageFileSize
                FROM passport_application a
                LEFT JOIN ent_product p ON p.id = a.product_id AND p.deleted = 0
                LEFT JOIN carbon_passport cp ON cp.application_id = a.id
                LEFT JOIN data_package pkg ON pkg.id = a.data_package_id AND pkg.deleted = 0
                LEFT JOIN sys_file pf ON pf.id = pkg.package_file_id AND pf.deleted = 0
                WHERE a.org_id = ? AND a.deleted = 0
                ORDER BY COALESCE(cp.issue_time, a.issued_time, a.submit_time, a.create_time) DESC, a.id DESC
                LIMIT 100
                """, orgId);
        Set<Long> applicationIds = new HashSet<>();
        for (Map<String, Object> row : applications) {
            Object id = row.get("applicationId");
            if (id instanceof Number number) {
                applicationIds.add(number.longValue());
            }
        }

        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : applications) {
            out.add(new LinkedHashMap<>(row));
        }
        List<CarbonPassport> passports = passportMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<CarbonPassport>()
                        .eq(CarbonPassport::getOrgId, orgId)
                        .orderByDesc(CarbonPassport::getIssueTime)
                        .last("limit 100"));
        for (CarbonPassport p : passports) {
            if (p.getApplicationId() != null && applicationIds.contains(p.getApplicationId())) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("no", p.getPassportNo());
            row.put("passportNo", p.getPassportNo());
            row.put("product", p.getProductName());
            row.put("standard", p.getStandard());
            row.put("status", p.getStatus());
            row.put("applyTime", p.getIssueTime());
            row.put("intensity", p.getIntensity());
            row.put("totalCo2e", p.getTotalCo2e());
            row.put("verifyToken", p.getVerifyToken());
            row.put("signerName", p.getSignerName());
            out.add(row);
        }
        attachAttachments(out, orgId);
        return Result.ok(out);
    }

    /** 申请附件：数据包文件 + 证据链文件；无附件时返回空数组，前端明确空态。 */
    private void attachAttachments(List<Map<String, Object>> rows, Long orgId) {
        Map<Long, List<Map<String, Object>>> evidence = new java.util.HashMap<>();
        try {
            List<Map<String, Object>> files = jdbc.queryForList("""
                    SELECT e.biz_id AS applicationId, f.id AS fileId, f.file_name AS fileName,
                           f.sha256 AS hash, f.file_size AS fileSize
                    FROM ent_evidence_chain e
                    JOIN sys_file f ON f.id = e.file_id AND f.deleted = 0
                    WHERE e.deleted = 0 AND e.biz_type = 'PASSPORT' AND e.org_id = ?
                      AND e.biz_id IN (SELECT id FROM passport_application WHERE org_id = ? AND deleted = 0)
                    ORDER BY e.sort, e.id
                    """, orgId, orgId);
            for (Map<String, Object> file : files) {
                Object appId = file.get("applicationId");
                if (!(appId instanceof Number number)) {
                    continue;
                }
                Map<String, Object> attachment = new LinkedHashMap<>();
                attachment.put("fileId", file.get("fileId"));
                attachment.put("name", file.get("fileName"));
                attachment.put("hash", file.get("hash"));
                attachment.put("size", file.get("fileSize"));
                attachment.put("type", "EVIDENCE");
                attachment.put("url", "/api/v1/files/" + file.get("fileId") + "/download");
                evidence.computeIfAbsent(number.longValue(), key -> new ArrayList<>()).add(attachment);
            }
        } catch (Exception e) {
            // 证据表未迁移/无附件时保持空列表，不影响申请列表
        }
        for (Map<String, Object> row : rows) {
            List<Map<String, Object>> attachments = new ArrayList<>();
            Object appId = row.get("applicationId");
            if (appId instanceof Number number) {
                attachments.addAll(evidence.getOrDefault(number.longValue(), List.of()));
            }
            Object packageFileId = row.remove("packageFileId");
            Object packageFileName = row.remove("packageFileName");
            Object packageFileSha = row.remove("packageFileSha");
            Object packageFileSize = row.remove("packageFileSize");
            Object packageHasFile = row.get("packageHasFile");
            row.put("packageHasFile", packageHasFile instanceof Number n && n.intValue() == 1);
            if (packageFileId instanceof Number number && number.longValue() > 0) {
                Map<String, Object> attachment = new LinkedHashMap<>();
                attachment.put("fileId", number.longValue());
                attachment.put("name", packageFileName);
                attachment.put("hash", packageFileSha);
                attachment.put("size", packageFileSize);
                attachment.put("type", "PACKAGE");
                attachment.put("url", "/api/v1/files/" + number.longValue() + "/download");
                attachments.add(0, attachment);
            }
            row.put("attachments", attachments);
        }
    }

    /**
     * 申请页可选数据包：返回核算期、状态、是否有可下载文件与明细数，
     * 顺序为“有文件优先，其次最新”，前端默认选中第一条。
     */
    @GetMapping("/data-packages")
    public Result<List<Map<String, Object>>> dataPackages(@RequestParam(required = false) String product) {
        Long orgId = currentOrgId();
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT p.id, p.package_no AS no, p.period, p.status, p.package_type AS packageType,
                       p.product_id AS productId, ep.product_name AS productName,
                       p.package_file_id AS fileId, f.file_name AS fileName, f.file_size AS fileSize,
                       CASE WHEN f.id IS NULL THEN 0 ELSE 1 END AS hasFile,
                       (SELECT COUNT(*) FROM data_package_item i
                        WHERE i.package_id = p.id AND i.include_flag = 1) AS items,
                       p.create_time AS createTime
                FROM data_package p
                LEFT JOIN ent_product ep ON ep.id = p.product_id AND ep.deleted = 0
                LEFT JOIN sys_file f ON f.id = p.package_file_id AND f.deleted = 0
                WHERE p.org_id = ? AND p.deleted = 0
                  AND p.status IN ('SUBMITTED','BUILT','RETURNED','REVIEWING','PASSED')
                ORDER BY (p.package_file_id IS NULL), p.create_time DESC, p.id DESC
                LIMIT 100
                """, orgId);
        Long productId = null;
        if (product != null && !product.isBlank()) {
            List<Long> ids = jdbc.queryForList(
                    "SELECT id FROM ent_product WHERE org_id=? AND product_name=? AND deleted=0 "
                            + "ORDER BY id DESC LIMIT 1",
                    Long.class, orgId, product.trim());
            productId = ids.isEmpty() ? null : ids.get(0);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Object rowProductId = row.get("productId");
            if (productId != null && rowProductId instanceof Number number
                    && number.longValue() != productId) {
                continue;
            }
            Object hasFile = row.get("hasFile");
            row.put("hasFile", hasFile instanceof Number n && n.intValue() == 1);
            out.add(row);
        }
        return Result.ok(out);
    }

    @GetMapping("/products")
    public Result<List<Map<String, Object>>> products() {
        return Result.ok(jdbc.queryForList(
                "SELECT id, product_name, function_unit FROM ent_product "
                        + "WHERE org_id=? AND deleted=0 AND status='ENABLED' ORDER BY id DESC",
                currentOrgId()));
    }

    /** 企业产品建档：新企业先建产品，随后即可发起护照申请。 */
    @PostMapping("/products")
    @Transactional(rollbackFor = Exception.class)
    public Result<Map<String, Object>> createProduct(@RequestBody Map<String, Object> body) {
        String name = body.get("productName") == null ? "" : body.get("productName").toString().trim();
        if (name.isEmpty()) {
            return Result.fail(400, "产品名称 productName 必填");
        }
        if (name.length() > 128) {
            return Result.fail(400, "产品名称最多 128 字");
        }
        Long orgId = currentOrgId();
        Long duplicates = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ent_product WHERE org_id=? AND product_name=? AND deleted=0",
                Long.class, orgId, name);
        if (duplicates != null && duplicates > 0) {
            return Result.fail(409, "产品已存在：" + name);
        }
        BigDecimal annualOutput = null;
        if (body.get("annualOutput") != null && !body.get("annualOutput").toString().isBlank()) {
            try {
                annualOutput = new BigDecimal(body.get("annualOutput").toString().trim());
            } catch (NumberFormatException e) {
                return Result.fail(400, "年产量 annualOutput 必须是数字");
            }
            if (annualOutput.compareTo(BigDecimal.ZERO) < 0) {
                return Result.fail(400, "年产量 annualOutput 不能为负数");
            }
        }
        String productCode = optionalText(body.get("productCode"), 64);
        String category = optionalText(body.get("productCategory"), 64);
        String functionUnit = optionalText(body.get("functionUnit"), 64);
        String productionLine = optionalText(body.get("productionLine"), 128);
        jdbc.update("""
                INSERT INTO ent_product
                  (org_id, product_code, product_name, product_category, function_unit,
                   annual_output, production_line, status, create_time, update_time)
                VALUES (?,?,?,?,?,?,?, 'ENABLED', NOW(), NOW())
                """, orgId, productCode, name, category, functionUnit, annualOutput, productionLine);
        Long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        if (id == null || id <= 0) {
            throw new BizException(500, "产品保存失败，请稍后重试");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id);
        out.put("productName", name);
        out.put("functionUnit", functionUnit == null ? "1 t" : functionUnit);
        out.put("status", "ENABLED");
        out.put("created", true);
        return Result.ok(out);
    }

    private String optionalText(Object value, int maxLength) {
        if (value == null || value.toString().isBlank()) {
            return null;
        }
        String text = value.toString().trim();
        if (text.length() > maxLength) {
            throw new BizException(400, "字段长度超过 " + maxLength + " 字");
        }
        return text;
    }

    /** 护照申请关联数据包：显式传入则校验归属，否则自动关联最新且有文件的数据包。 */
    private Long resolveDataPackage(Map<String, String> body, Long orgId) {
        Object raw = body.get("dataPackageId");
        if (raw != null && !String.valueOf(raw).isBlank()) {
            long id;
            try {
                id = Long.parseLong(String.valueOf(raw).trim());
            } catch (NumberFormatException e) {
                throw new BizException(400, "数据包 id 无效");
            }
            List<Long> owned = jdbc.queryForList(
                    "SELECT id FROM data_package WHERE id=? AND org_id=? AND deleted=0",
                    Long.class, id, orgId);
            if (owned.isEmpty()) {
                throw new BizException(400, "数据包不存在或不属于当前企业");
            }
            return id;
        }
        // 旧逻辑按 product_id 优先导致旧包压过新导出的包；改为“有文件优先，其次最新”。
        List<Long> latest = jdbc.queryForList("""
                SELECT id FROM data_package
                WHERE org_id=? AND deleted=0
                  AND status IN ('SUBMITTED','BUILT','RETURNED','REVIEWING','PASSED')
                ORDER BY (package_file_id IS NULL), create_time DESC, id DESC
                LIMIT 1
                """, Long.class, orgId);
        return latest.isEmpty() ? null : latest.get(0);
    }

    /** 新建护照申请：写入 passport_application（DRAFT），签发前不创建 carbon_passport */
    @PostMapping("/apply")
    @Transactional(rollbackFor = Exception.class)
    public Result<Map<String, Object>> apply(@RequestBody Map<String, String> body) {
        String product = body.getOrDefault("product", "").trim();
        String standard = body.getOrDefault("standard", "ISO 14067").trim();
        if (product.isBlank()) {
            return Result.fail(400, "产品名称 product 必填");
        }
        if (standard.isBlank()) {
            standard = "ISO 14067";
        }
        Long orgId = currentOrgId();
        Long userId = SecurityUtils.userId();

        List<Long> productIds = jdbc.queryForList(
                "SELECT id FROM ent_product WHERE org_id=? AND product_name=? AND deleted=0 "
                        + "ORDER BY id DESC LIMIT 1",
                Long.class, orgId, product);
        if (productIds.isEmpty()) {
            return Result.fail(400, "请选择企业已有产品");
        }
        Long productId = productIds.get(0);
        Long dataPackageId = resolveDataPackage(body, orgId);

        String tempNo = "TMP-" + UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO passport_application
                      (application_no, org_id, product_id, data_package_id, product_name, apply_type, standard,
                       status, create_by, create_time)
                    VALUES (?,?,?,?,?,?,?, 'DRAFT', ?, NOW())
                    """, tempNo, orgId, productId, dataPackageId, product, applyTypeOf(standard), standard, userId);
        } catch (Exception e) {
            throw new BizException(500, "护照申请保存失败，请稍后重试");
        }
        Long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        if (id == null || id <= 0) {
            throw new BizException(500, "护照申请保存失败，请稍后重试");
        }
        String no = "SQ-" + LocalDate.now().getYear() + "-" + String.format("%04d", id);
        jdbc.update("UPDATE passport_application SET application_no=? WHERE id=?", no, id);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("no", no);
        out.put("status", "DRAFT");
        out.put("dataPackageId", dataPackageId);
        out.put("step", "草稿已保存，可补充核算报告后提交省审");
        return Result.ok(out);
    }

    /** 企业提交护照申请 → 触发省厅初审队列（状态 PENDING_GOV） */
    @PostMapping("/submit/{applicationNo}")
    public Result<Map<String, Object>> submit(@PathVariable String applicationNo) {
        Long orgId = currentOrgId();
        int updated = jdbc.update("""
                UPDATE passport_application
                SET status='PENDING_GOV', submit_time=NOW(), update_time=NOW()
                WHERE application_no=? AND org_id=? AND deleted=0 AND status='DRAFT'
                """, applicationNo, orgId);
        if (updated == 0) {
            List<String> statuses = jdbc.queryForList(
                    "SELECT status FROM passport_application "
                            + "WHERE application_no=? AND org_id=? AND deleted=0 LIMIT 1",
                    String.class, applicationNo, orgId);
            if (statuses.isEmpty()) {
                return Result.fail(404, "护照申请不存在或无权操作");
            }
            return Result.fail(400, "当前状态 [" + statuses.get(0) + "] 不可提交");
        }
        return Result.ok(Map.of("no", applicationNo, "status", "PENDING_GOV", "msg", "已提交省厅初审"));
    }

    /** 把前端展示标准映射到 passport_application.apply_type 字典码 */
    private String applyTypeOf(String standard) {
        String s = standard == null ? "" : standard.trim();
        String lower = s.toLowerCase();
        if (lower.contains("cbam")) {
            return "CBAM";
        }
        if (lower.contains("battery") || s.contains("电池")) {
            return "EU_BATTERY";
        }
        return "CARBON_FOOTPRINT";
    }
}
