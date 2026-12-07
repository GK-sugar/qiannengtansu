package com.qnct.controller.enterprise;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.entity.FinCreditApply;
import com.qnct.event.BizNotificationEvent;
import com.qnct.mapper.FinCreditApplyMapper;
import com.qnct.security.SecurityUtils;
import com.qnct.service.CreditScoreService;
import com.qnct.util.IdGen;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 企业端 · 绿色金融：F7 信誉分 + F8 预授信额度（基于企业排放数据实时测算）
 */
@RestController
@RequestMapping("/api/v1/enterprise/finance")
public class FinanceController {

    private final CreditScoreService credit;
    private final FinCreditApplyMapper applyMapper;
    private final ApplicationEventPublisher events;

    public FinanceController(CreditScoreService credit, FinCreditApplyMapper applyMapper,
                             ApplicationEventPublisher events) {
        this.credit = credit;
        this.applyMapper = applyMapper;
        this.events = events;
    }

    @GetMapping("/profile")
    public Result<Map<String, Object>> profile() {
        return Result.ok(credit.profileForOrg(SecurityUtils.orgId()));
    }

    /** 本企业授信申请与批复结果（银行审批由管理端完成，额度回写金融档案） */
    @GetMapping("/applications")
    public Result<java.util.List<Map<String, Object>>> applications() {
        Long orgId = SecurityUtils.orgId();
        var rows = applyMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<FinCreditApply>()
                .eq(FinCreditApply::getOrgId, orgId)
                .orderByDesc(FinCreditApply::getId)
                .last("limit 50"));
        java.util.List<Map<String, Object>> out = new java.util.ArrayList<>();
        for (FinCreditApply a : rows) {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("id", a.getId());
            m.put("applyNo", a.getApplyNo());
            m.put("bankName", a.getBankName());
            m.put("applyQuota", a.getApplyQuota());
            m.put("approvedQuota", a.getApprovedQuota());
            m.put("purpose", a.getPurpose());
            m.put("status", a.getStatus());
            m.put("reviewComment", a.getReviewComment());
            m.put("reviewTime", a.getReviewTime());
            m.put("createTime", a.getCreateTime());
            out.add(m);
        }
        return Result.ok(out);
    }

    @PostMapping("/apply")
    public Result<Map<String, Object>> apply(@RequestBody Map<String, Object> body) {
        Long orgId = SecurityUtils.orgId();
        FinCreditApply a = new FinCreditApply();
        a.setApplyNo(IdGen.bizNo("FI"));
        a.setOrgId(orgId);
        a.setBankName(str(body.get("bankName"), "贵州银行绿色金融部"));
        a.setApplyQuota(dec(body.get("applyQuota"), new BigDecimal("1200")));
        a.setPurpose(str(body.get("purpose"), "减排改造"));
        a.setRemark(str(body.get("remark"), ""));
        a.setStatus("SUBMITTED");
        a.setCreateTime(LocalDateTime.now());
        a.setUpdateTime(LocalDateTime.now());
        try {
            applyMapper.insert(a);
        } catch (Exception e) {
            throw new BizException(500, "授信申请提交失败，请稍后重试");
        }
        events.publishEvent(new BizNotificationEvent("FINANCE", null, 1L,
                "绿色金融授信申请", "企业 " + orgId + " 提交授信申请 " + a.getApplyNo()
                        + "，申请额度 " + a.getApplyQuota() + " 万元，用途 " + a.getPurpose() + "。"));
        return Result.ok(Map.of("applyNo", a.getApplyNo(), "status", "SUBMITTED",
                "note", "预授信申请已提交银行端，等待审批"));
    }

    private static String str(Object o, String def) {
        if (o == null) {
            return def;
        }
        String s = String.valueOf(o).trim();
        return s.isEmpty() ? def : s;
    }

    private static BigDecimal dec(Object o, BigDecimal def) {
        try {
            return o == null || String.valueOf(o).isBlank() ? def : new BigDecimal(String.valueOf(o));
        } catch (NumberFormatException e) {
            return def;
        }
    }
}