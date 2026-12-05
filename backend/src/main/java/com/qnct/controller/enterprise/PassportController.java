package com.qnct.controller.enterprise;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.entity.CarbonPassport;
import com.qnct.mapper.CarbonPassportMapper;
import com.qnct.security.SecurityUtils;
import com.qnct.service.PassportService;
import com.qnct.util.IdGen;
import com.qnct.util.Sha256Util;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
                       COALESCE(p.product_name, cp.product_name) AS product,
                       COALESCE(cp.standard, a.apply_type) AS standard,
                       COALESCE(cp.status, a.status) AS status,
                       COALESCE(cp.issue_time, a.issued_time, a.submit_time, a.create_time) AS applyTime,
                       cp.passport_no AS passportNo, cp.intensity, cp.total_co2e AS totalCo2e,
                       cp.verify_token AS verifyToken, cp.signer_name AS signerName,
                       cp.id AS passportId
                FROM passport_application a
                LEFT JOIN ent_product p ON p.id = a.product_id AND p.deleted = 0
                LEFT JOIN carbon_passport cp ON cp.application_id = a.id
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

        List<Map<String, Object>> out = new ArrayList<>(applications);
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
        return Result.ok(out);
    }

    /** 新建护照申请 —— 申请单与护照壳同事务落库（DRAFT），后续由省厅初审启动状态机 */
    @PostMapping("/apply")
    @Transactional
    public Result<Map<String, Object>> apply(@RequestBody Map<String, String> body) {
        String product = body.getOrDefault("product", "");
        String standard = body.getOrDefault("standard", "ISO 14067");
        if (product.isBlank()) {
            return Result.fail(400, "产品名称 product 必填");
        }

        Long orgId = currentOrgId();
        String no = IdGen.passportNo();
        KeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO passport_application (application_no,org_id,apply_type,apply_desc,status,create_by,create_time,update_time,deleted) "
                            + "VALUES (?,?, 'CARBON_FOOTPRINT', ?, 'DRAFT', ?, NOW(), NOW(), 0)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, no);
            ps.setLong(2, orgId);
            ps.setString(3, product);
            ps.setLong(4, SecurityUtils.userId());
            return ps;
        }, kh);
        Number key = kh.getKey();
        if (key == null) {
            throw new BizException(500, "护照申请保存失败，请稍后重试");
        }

        CarbonPassport p = new CarbonPassport();
        p.setPassportNo(no);
        p.setApplicationId(key.longValue());
        p.setOrgId(orgId);
        p.setProductName(product);
        p.setStandard(standard);
        p.setStatus("DRAFT");
        p.setTotalCo2e(BigDecimal.ZERO);
        p.setIntensity(BigDecimal.ZERO);
        // 表结构要求非空：草稿阶段先发放验真令牌与占位签发时间，正式签发时由 PassportService 覆盖
        p.setVerifyToken(Sha256Util.hex(no + System.nanoTime()).substring(0, 48));
        p.setIssueTime(LocalDateTime.now());
        passportMapper.insert(p);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("no", no);
        out.put("status", "DRAFT");
        out.put("step", "草稿已保存，可补充核算报告后提交省审");
        return Result.ok(out);
    }

    /** 企业提交护照申请 → 触发省厅初审队列（状态 PENDING_GOV），申请单与护照状态同步推进 */
    @PostMapping("/submit/{passportNo}")
    @Transactional
    public Result<Map<String, Object>> submit(@PathVariable String passportNo) {
        Long orgId = currentOrgId();
        CarbonPassport p = passportMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<CarbonPassport>()
                        .eq(CarbonPassport::getPassportNo, passportNo)
                        .eq(CarbonPassport::getOrgId, orgId));
        if (p == null) {
            return Result.fail(404, "护照申请不存在或无权操作");
        }
        if (!"DRAFT".equals(p.getStatus())) {
            return Result.fail(400, "当前状态 [" + p.getStatus() + "] 不可提交");
        }
        p.setStatus("PENDING_GOV");
        passportMapper.updateById(p);
        jdbc.update("UPDATE passport_application pa JOIN carbon_passport p ON p.application_id=pa.id "
                        + "SET pa.status='PENDING_GOV', pa.submit_time=NOW(), pa.update_time=NOW() "
                        + "WHERE p.passport_no=? AND pa.deleted=0",
                passportNo);
        return Result.ok(Map.of("no", passportNo, "status", "PENDING_GOV", "msg", "已提交省厅初审"));
    }
}
