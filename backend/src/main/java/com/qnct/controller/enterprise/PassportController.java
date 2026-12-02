package com.qnct.controller.enterprise;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.entity.CarbonPassport;
import com.qnct.mapper.CarbonPassportMapper;
import com.qnct.security.SecurityUtils;
import com.qnct.service.PassportService;
import com.qnct.util.IdGen;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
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

    /** 新建护照申请 —— 落库为 DRAFT 状态，后续由省厅初审启动状态机 */
    @PostMapping("/apply")
    public Result<Map<String, Object>> apply(@RequestBody Map<String, String> body) {
        String product = body.getOrDefault("product", "");
        String standard = body.getOrDefault("standard", "ISO 14067");
        if (product.isBlank()) {
            return Result.fail(400, "产品名称 product 必填");
        }

        String no = IdGen.passportNo();
        CarbonPassport p = new CarbonPassport();
        p.setPassportNo(no);
        p.setOrgId(currentOrgId());
        p.setProductName(product);
        p.setStandard(standard);
        p.setStatus("DRAFT");
        p.setTotalCo2e(BigDecimal.ZERO);
        p.setIntensity(BigDecimal.ZERO);

        try {
            passportMapper.insert(p);
        } catch (Exception e) {
            throw new BizException(500, "护照申请保存失败，请稍后重试");
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("no", no);
        out.put("status", "DRAFT");
        out.put("step", "草稿已保存，可补充核算报告后提交省审");
        return Result.ok(out);
    }

    /** 企业提交护照申请 → 触发省厅初审队列（状态 PENDING_GOV） */
    @PostMapping("/submit/{passportNo}")
    public Result<Map<String, Object>> submit(@PathVariable String passportNo) {
        Long orgId = currentOrgId();
        try {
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
            return Result.ok(Map.of("no", passportNo, "status", "PENDING_GOV", "msg", "已提交省厅初审"));
        } catch (Exception e) {
            return Result.fail(500, "提交失败：" + e.getMessage());
        }
    }
}
