package com.qnct.controller.national;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.entity.NatFinalIssue;
import com.qnct.mapper.NatFinalIssueMapper;
import com.qnct.security.SecurityUtils;
import com.qnct.service.PassportService;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 国家级审批部门 · 终审与发证中心
 *   - 待终审清单：核查机构复核结论 PASSED 后进入国家级终审队列
 *   - 终审通过：签发碳足迹护照（F11 防伪令牌 + 二维码），写入 F10 哈希链存证
 *   - 终审驳回：回写 REJECTED 与驳回原因，退回核查机构
 */
@RestController
@RequestMapping("/api/v1/national/issuance")
public class NationalFinalIssueController {

    private final NatFinalIssueMapper finalIssueMapper;
    private final PassportService passportService;
    private final JdbcTemplate jdbc;

    public NationalFinalIssueController(NatFinalIssueMapper finalIssueMapper, PassportService passportService,
                                        JdbcTemplate jdbc) {
        this.finalIssueMapper = finalIssueMapper;
        this.passportService = passportService;
        this.jdbc = jdbc;
    }

    /** 待终审清单：仅返回 nat_final_issue 中真实待终审记录。 */
    @GetMapping("/pending")
    public Result<List<Map<String, Object>>> pending() {
        List<Map<String, Object>> out = new ArrayList<>();
        try {
            List<NatFinalIssue> rows = finalIssueMapper.selectList(
                    new QueryWrapper<NatFinalIssue>().eq("status", "PENDING").orderByDesc("create_time"));
            if (rows != null) {
                for (NatFinalIssue r : rows) {
                    out.add(toRow(r));
                }
            }
        } catch (Exception ignored) {
            // 查询失败时返回真实空列表，不再用演示申请兜底。
        }
        return Result.ok(out);
    }

    /** 终审决定：approval=true 签发护照（F10+F11），false 驳回退回 */
    @PostMapping("/decide")
    @Transactional
    public Result<Map<String, Object>> decide(@RequestBody Map<String, String> body) {
        String no = body.getOrDefault("applicationNo", "").trim();
        if (no.isEmpty()) {
            return Result.fail(400, "申请单号 applicationNo 不能为空");
        }
        boolean approval = !"false".equalsIgnoreCase(body.getOrDefault("approval", "true"));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("applicationNo", no);

        NatFinalIssue rec = new NatFinalIssue();
        rec.setApplicationNo(no);
        rec.setEntName(body.getOrDefault("entName", "贵州黔能矿业有限责任公司"));
        rec.setOrgId(parseLong(body.getOrDefault("orgId", "1001"), 1001L));
        rec.setPeriod(body.getOrDefault("period", "2026-Q3"));
        rec.setProductName(body.getOrDefault("productName", "精煤（洗选产品）"));
        rec.setAgencyConclusion("REJECTED".equals(body.getOrDefault("agencyConclusion", "")) ? "REJECTED" : "PASSED");
        rec.setTotalCo2e(parseDecimal(body.getOrDefault("totalCo2e", "3842.75"), new BigDecimal("3842.75")));
        rec.setIntensity(parseDecimal(body.getOrDefault("intensity", "0.1842"), new BigDecimal("0.1842")));
        rec.setCreateTime(LocalDateTime.now());
        rec.setUpdateTime(LocalDateTime.now());

        if (!approval) {
            rec.setStatus("REJECTED");
            try {
                finalIssueMapper.insert(rec);
            } catch (Exception e) {
                throw new BizException(500, "驳回结果保存失败：" + e.getMessage());
            }
            jdbc.update("UPDATE passport_application SET status='REJECTED', update_time=NOW() "
                    + "WHERE application_no=? AND deleted=0 AND status<>'ISSUED'", no);
            result.put("approval", false);
            result.put("status", "REJECTED");
            result.put("rejectReason", body.getOrDefault("rejectReason", "终审未通过（原因未填写）"));
            result.put("decidedAt", LocalDateTime.now().toString());
            return Result.ok(result);
        }

        // 终审必须挂在真实申请单上：已存在则复用（以库内 org 为准），缺失则按申请单号补建
        Map<String, Object> app = resolveApplication(no, rec.getOrgId(), rec.getProductName());
        long applicationId = ((Number) app.get("id")).longValue();
        rec.setOrgId(((Number) app.get("org_id")).longValue());

        // 终审通过：签发防伪护照 → 写入哈希链存证（F10）→ 生成防伪令牌（F11）
        Map<String, Object> issued = passportService.issue(
                rec.getOrgId(), applicationId, rec.getProductName(), "ISO 14067 / CBAM",
                rec.getTotalCo2e(), rec.getIntensity(), "国家应对气候变化战略中心 · 周司长");

        rec.setStatus("APPROVED");
        rec.setPassportNo((String) issued.get("passportNo"));
        rec.setVerifyToken((String) issued.get("verifyToken"));
        // 链上序号取哈希链真实返回的 blockSeq，保证发证记录可与链上区块对账
        Object seq = issued.get("hashChainSeq");
        rec.setHashChainSeq(seq instanceof Number n ? n.longValue() : null);
        rec.setSignerName("国家应对气候变化战略中心 · 周司长");
        rec.setIssueTime(LocalDateTime.now());
        try {
            finalIssueMapper.insert(rec);
        } catch (Exception e) {
            throw new BizException(500, "发证记录保存失败：" + e.getMessage());
        }
        jdbc.update("UPDATE passport_application SET status='ISSUED', issued_time=NOW(), update_time=NOW() WHERE id=?",
                applicationId);

        result.put("approval", true);
        result.put("status", "APPROVED");
        result.put("passportNo", issued.get("passportNo"));
        result.put("verifyToken", issued.get("verifyToken"));
        result.put("hashChainSeq", rec.getHashChainSeq());
        result.put("hashValue", issued.get("hashValue"));
        result.put("validFrom", issued.get("validFrom"));
        result.put("validTo", issued.get("validTo"));
        result.put("signer", rec.getSignerName());
        result.put("issuedAt", LocalDateTime.now().toString());
        return Result.ok(result);
    }

    /** 终审以申请单为准：查 passport_application，缺档时按申请单号补建（来源国家级终审） */
    private Map<String, Object> resolveApplication(String no, Long orgId, String productName) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, org_id FROM passport_application WHERE application_no=? AND deleted=0", no);
        if (!rows.isEmpty()) {
            return rows.get(0);
        }
        KeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO passport_application (application_no,org_id,apply_type,apply_desc,status,create_by,create_time,update_time,deleted) "
                            + "VALUES (?,?,?,?,'PENDING_NATIONAL',?,NOW(),NOW(),0)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, no);
            ps.setLong(2, orgId);
            ps.setString(3, "CARBON_FOOTPRINT");
            ps.setString(4, "国家级终审签发：" + productName);
            ps.setLong(5, SecurityUtils.userId());
            return ps;
        }, kh);
        Number key = kh.getKey();
        if (key == null) {
            throw new BizException(500, "申请单建档失败");
        }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", key.longValue());
        row.put("org_id", orgId);
        return row;
    }

    /** 已签发护照列表：仅返回 nat_final_issue 中真实签发记录。 */
    @GetMapping("/issued")
    public Result<List<Map<String, Object>>> issued() {
        List<Map<String, Object>> out = new ArrayList<>();
        try {
            List<NatFinalIssue> rows = finalIssueMapper.selectList(
                    new QueryWrapper<NatFinalIssue>().eq("status", "APPROVED").orderByDesc("issue_time"));
            if (rows != null) {
                for (NatFinalIssue r : rows) {
                    out.add(toRow(r));
                }
            }
        } catch (Exception ignored) {
            // 查询失败时返回真实空列表，不再生成演示护照号或区块号。
        }
        return Result.ok(out);
    }

    private Map<String, Object> toRow(NatFinalIssue r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("applicationNo", r.getApplicationNo());
        m.put("passportNo", r.getPassportNo());
        m.put("entName", r.getEntName());
        m.put("period", r.getPeriod());
        m.put("productName", r.getProductName());
        m.put("agencyConclusion", r.getAgencyConclusion());
        m.put("status", r.getStatus());
        m.put("totalCo2e", r.getTotalCo2e());
        m.put("intensity", r.getIntensity());
        m.put("hashChainSeq", r.getHashChainSeq());
        m.put("verifyToken", r.getVerifyToken());
        m.put("signerName", r.getSignerName());
        m.put("issueTime", r.getIssueTime());
        m.put("createTime", r.getCreateTime());
        return m;
    }

    private long parseLong(String s, long def) {
        try {
            return Long.parseLong(s);
        } catch (Exception e) {
            return def;
        }
    }

    private BigDecimal parseDecimal(String s, BigDecimal def) {
        try {
            return new BigDecimal(s);
        } catch (Exception e) {
            return def;
        }
    }
}