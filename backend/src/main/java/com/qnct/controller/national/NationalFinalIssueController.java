package com.qnct.controller.national;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.entity.NatFinalIssue;
import com.qnct.mapper.NatFinalIssueMapper;
import com.qnct.security.SecurityUtils;
import com.qnct.service.PassportService;
import com.qnct.util.CarbonUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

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

    private static final Logger log = LoggerFactory.getLogger(NationalFinalIssueController.class);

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
        } catch (Exception e) {
            log.warn("终审待办查询失败，返回空列表", e);
        }
        return Result.ok(out);
    }

    /** 终审决定：approval=true 签发护照（F10+F11），false 驳回退回 */
    @PostMapping("/decide")
    @Transactional(rollbackFor = Exception.class)
    public Result<Map<String, Object>> decide(@RequestBody Map<String, String> body) {
        String no = body.getOrDefault("applicationNo", "").trim();
        if (no.isEmpty()) {
            return Result.fail(400, "申请单号 applicationNo 不能为空");
        }
        boolean approval = !"false".equalsIgnoreCase(body.getOrDefault("approval", "true"));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("applicationNo", no);

        // 锁住终审行：并发终审同一申请时，后到事务在锁释放后会读到 APPROVED 并返回 409，
        // 不会两个事务同时走到签发/上链（否则哈希链并发写入会争锁）。
        List<Long> locked = jdbc.queryForList(
                "SELECT id FROM nat_final_issue WHERE application_no=? AND deleted=0 FOR UPDATE",
                Long.class, no);
        if (locked.isEmpty()) {
            return Result.fail(404, "该申请不在国家级终审队列");
        }

        NatFinalIssue rec = finalIssueMapper.selectOne(new QueryWrapper<NatFinalIssue>()
                .eq("application_no", no).last("limit 1"));
        if (rec == null) {
            return Result.fail(404, "该申请不在国家级终审队列");
        }
        if ("APPROVED".equals(rec.getStatus())) {
            return Result.fail(409, "该申请已终审签发，请勿重复操作");
        }
        if (!"PENDING".equals(rec.getStatus())) {
            return Result.fail(409, "该申请当前状态不可终审：" + rec.getStatus());
        }

        if (!approval) {
            rec.setStatus("REJECTED");
            rec.setUpdateTime(LocalDateTime.now());
            try {
                finalIssueMapper.updateById(rec);
            } catch (Exception e) {
                log.error("终审驳回保存失败，applicationNo={}", no, e);
                throw new BizException(500, "驳回结果保存失败，请稍后重试");
            }
            jdbc.update("UPDATE passport_application SET status='REJECTED', update_time=NOW() "
                    + "WHERE application_no=? AND deleted=0 AND status<>'ISSUED'", no);
            result.put("approval", false);
            result.put("status", "REJECTED");
            result.put("rejectReason", body.getOrDefault("rejectReason", "终审未通过（原因未填写）"));
            result.put("decidedAt", LocalDateTime.now().toString());
            return Result.ok(result);
        }

        // 申请单必须存在，carbon_passport.application_id 为 NOT NULL，不能用占位值
        Map<String, Object> application = requireApplication(no);
        Long applicationId = asLong(application.get("id"));
        Long orgId = rec.getOrgId() != null ? rec.getOrgId() : asLong(application.get("org_id"));
        if (applicationId == null || orgId == null) {
            return Result.fail(400, "申请单缺少企业或主键信息，无法签发");
        }

        // 终审通过：签发防伪护照 → 写入哈希链存证（F10）→ 生成防伪令牌（F11）
        // nat_final_issue 存 tCO2e，carbon_passport / 哈希链按 kgCO2e 存储
        Map<String, Object> issued = passportService.issue(
                orgId, applicationId, rec.getProductName(), "ISO 14067 / CBAM",
                CarbonUnit.tToKg(rec.getTotalCo2e()), CarbonUnit.tToKg(rec.getIntensity()),
                "国家应对气候变化战略中心 · 周司长", SecurityUtils.userId());

        rec.setStatus("APPROVED");
        rec.setPassportNo((String) issued.get("passportNo"));
        rec.setVerifyToken((String) issued.get("verifyToken"));
        // 链上序号取哈希链真实返回的 blockSeq，保证发证记录可与链上区块对账
        Object seq = issued.get("hashChainSeq");
        rec.setHashChainSeq(seq instanceof Number n ? n.longValue() : null);
        rec.setSignerName("国家应对气候变化战略中心 · 周司长");
        rec.setIssueTime(LocalDateTime.now());
        rec.setUpdateTime(LocalDateTime.now());
        try {
            finalIssueMapper.updateById(rec);
            jdbc.update("UPDATE passport_application SET status='ISSUED', issued_time=?, update_time=NOW() "
                            + "WHERE application_no=? AND deleted=0",
                    rec.getIssueTime(), no);
        } catch (Exception e) {
            log.error("发证记录保存失败，applicationNo={}", no, e);
            throw new BizException(500, "发证记录保存失败，请稍后重试");
        }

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
        } catch (Exception e) {
            log.warn("已签发护照查询失败，返回空列表", e);
        }
        return Result.ok(out);
    }

    /** 已签发护照文件：返回后端生成的二维码与可打印护照文件（sys_file），供下载 */
    @GetMapping("/passport/{applicationNo}/document")
    public Result<Map<String, Object>> passportDocument(@PathVariable String applicationNo) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT p.passport_no, p.qr_img_file_id, p.passport_file_id, f.file_name "
                        + "FROM carbon_passport p LEFT JOIN sys_file f ON f.id=p.passport_file_id AND f.deleted=0 "
                        + "WHERE p.application_id=(SELECT id FROM passport_application "
                        + "WHERE application_no=? AND deleted=0 LIMIT 1) ORDER BY p.id DESC LIMIT 1",
                applicationNo);
        if (rows.isEmpty()) {
            return Result.fail(404, "该申请尚未签发护照文件");
        }
        Map<String, Object> m = new LinkedHashMap<>(rows.get(0));
        return Result.ok(m);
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

    /** 按申请单号取申请主键与企业，用于 carbon_passport.application_id / org_id 必填字段。 */
    private Map<String, Object> requireApplication(String applicationNo) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, org_id FROM passport_application WHERE application_no = ? AND deleted = 0 LIMIT 1",
                applicationNo);
        if (rows.isEmpty()) {
            throw new BizException(400, "申请单不存在，无法终审签发");
        }
        return rows.get(0);
    }

    private Long asLong(Object value) {
        return value instanceof Number n ? n.longValue() : null;
    }
}