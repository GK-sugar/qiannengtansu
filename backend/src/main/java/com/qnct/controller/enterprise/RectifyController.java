package com.qnct.controller.enterprise;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.config.RateLimit;
import com.qnct.dto.RectifyGenerateRequest;
import com.qnct.entity.EntRectifyIssue;
import com.qnct.event.BizNotificationEvent;
import com.qnct.mapper.EntRectifyIssueMapper;
import com.qnct.security.SecurityUtils;
import com.qnct.service.HashChainService;
import com.qnct.service.LlmGateway;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 企业端 · 整改计划生成与预算预估（最新模块）：
 *   GET  /issues          整改事项清单（初审退回/波动预警/核查退回）
 *   POST /generate        AI 生成措施清单 + 预算行（LLM 优先，无 Key 走模板）
 *   POST /budget/estimate 预算预估：各分项小计 + 10% 预备费
 *   POST /submit          提交审批并上链存证（F10）
 */
@RestController
@RequestMapping("/api/v1/enterprise/rectify")
public class RectifyController {

    private static final Logger log = LoggerFactory.getLogger(RectifyController.class);

    private final LlmGateway llm;
    private final HashChainService hashChain;
    private final EntRectifyIssueMapper issueMapper;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher events;

    public RectifyController(LlmGateway llm, HashChainService hashChain,
                             EntRectifyIssueMapper issueMapper, ObjectMapper objectMapper,
                             ApplicationEventPublisher events) {
        this.llm = llm;
        this.hashChain = hashChain;
        this.issueMapper = issueMapper;
        this.objectMapper = objectMapper;
        this.events = events;
    }

    @GetMapping("/issues")
    public Result<List<Map<String, Object>>> issues() {
        Long orgId = SecurityUtils.orgId();
        var rows = issueMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<EntRectifyIssue>()
                        .eq(EntRectifyIssue::getOrgId, orgId)
                        .orderByDesc(EntRectifyIssue::getCreateTime));
        return Result.ok(rows.stream().map(r -> Map.<String, Object>of(
                "issueNo", r.getIssueNo(), "source", r.getSourceType(), "topic", r.getTopic(),
                "risk", r.getRiskLevel(), "status", r.getStatus())).toList());
    }

    /** AI 生成：LLM（【此处需填入API Key】）→ 降级模板引擎 */
    @PostMapping("/generate")
    @RateLimit(requests = 5, seconds = 60, key = "ent:rectify")
    public Result<Map<String, Object>> generate(@Valid @RequestBody RectifyGenerateRequest req) {
        LlmGateway.PlanReply reply = llm.rectifyPlan(req.issueNo(), req.topic(), req.risk(), req.source());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("issueNo", req.issueNo());
        out.put("plan", reply.plan());
        out.put("budget", reply.budget());
        out.put("live", llm.live());
        return Result.ok(out);
    }

    /** 预算预估：小计 + 10% 预备费（四舍五入到元） */
    @PostMapping("/budget/estimate")
    public Result<Map<String, Object>> estimate(@RequestBody Map<String, Object> body) {
        try {
            List<LlmGateway.BudgetRow> rows = objectMapper.convertValue(body.get("rows"),
                    new TypeReference<List<LlmGateway.BudgetRow>>() {});
            BigDecimal subtotal = BigDecimal.ZERO;
            List<Map<String, Object>> detail = new ArrayList<>();
            for (LlmGateway.BudgetRow r : rows) {
                BigDecimal amount = BigDecimal.valueOf(r.qty()).multiply(BigDecimal.valueOf(r.price()))
                        .setScale(2, RoundingMode.HALF_UP);
                subtotal = subtotal.add(amount);
                detail.add(Map.of("cat", r.cat(), "qty", r.qty(), "unit", r.unit(), "price", r.price(), "amount", amount));
            }
            BigDecimal reserve = subtotal.multiply(new BigDecimal("0.10")).setScale(2, RoundingMode.HALF_UP);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("subtotal", subtotal);
            out.put("reserve", reserve);
            out.put("total", subtotal.add(reserve));
            out.put("detail", detail);
            out.put("rule", "各分项小计 + 10% 预备费（不可预见支出）");
            return Result.ok(out);
        } catch (Exception e) {
            log.warn("整改预算行解析失败", e);
            return Result.fail(400, "预算行数据格式不正确");
        }
    }

    /** 提交整改计划并上链存证：仅能提交本企业已存在的整改事项；重复提交幂等 */
    @PostMapping("/submit")
    @Transactional(rollbackFor = Exception.class)
    public Result<Map<String, Object>> submit(@RequestBody Map<String, Object> body) {
        String issueNo = body.get("issueNo") == null ? "" : String.valueOf(body.get("issueNo")).trim();
        if (issueNo.isEmpty()) {
            throw new BizException(400, "整改编号 issueNo 必填");
        }
        Long orgId = SecurityUtils.orgId();
        Long operatorId = SecurityUtils.userId();
        List<EntRectifyIssue> matches = issueMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<EntRectifyIssue>()
                        .eq(EntRectifyIssue::getIssueNo, issueNo));
        if (matches.isEmpty()) {
            throw new BizException(404, "整改事项不存在");
        }
        EntRectifyIssue issue = matches.get(0);
        if (!orgId.equals(issue.getOrgId())) {
            throw new BizException(403, "无权提交其他企业的整改事项");
        }
        if ("CLOSED".equals(issue.getStatus()) || "已闭环".equals(issue.getStatus())) {
            throw new BizException(409, "整改事项已闭环，不能重复提交");
        }
        if (issue.getSubmitTime() != null || issue.getHashChainSeq() != null) {
            Map<String, Object> done = new LinkedHashMap<>();
            done.put("submitted", true);
            done.put("already", true);
            done.put("blockSeq", issue.getHashChainSeq());
            return Result.ok(done);
        }

        String planJson;
        String budgetJson;
        try {
            planJson = objectMapper.writeValueAsString(body.get("plan"));
            budgetJson = objectMapper.writeValueAsString(body.get("budget"));
        } catch (Exception e) {
            throw new BizException(400, "整改计划或预算数据格式不正确");
        }
        issue.setSourceType(str(body.get("source"), issue.getSourceType(), "波动预警"));
        issue.setTopic(str(body.get("topic"), issue.getTopic(), ""));
        issue.setRiskLevel(str(body.get("risk"), issue.getRiskLevel(), "中"));
        issue.setStatus("RECTIFYING");
        issue.setPlanJson(planJson);
        issue.setBudgetJson(budgetJson);
        issue.setSubmitTime(LocalDateTime.now());
        issue.setUpdateTime(LocalDateTime.now());

        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("issueNo", issueNo);
        snap.put("orgId", orgId);
        snap.put("plan", body.get("plan"));
        snap.put("budget", body.get("budget"));
        snap.put("status", "RECTIFYING");
        var block = hashChain.append("RECTIFY", issue.getId(), issueNo, snap, operatorId);
        issue.setHashChainSeq(block.getBlockSeq());
        try {
            issueMapper.updateById(issue);
        } catch (Exception e) {
            throw new BizException(500, "整改计划保存失败，请稍后重试");
        }
        events.publishEvent(new BizNotificationEvent("RECTIFY", null, 1L,
                "企业提交整改计划", "企业 " + orgId + " 提交了整改事项 " + issueNo
                        + " 的措施与预算，已上链存证（区块 #" + block.getBlockSeq() + "），待审核。"));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("submitted", true);
        out.put("already", false);
        out.put("blockSeq", block.getBlockSeq());
        out.put("hash", block.getDataHash());
        return Result.ok(out);
    }

    private String str(Object value, String fallback, String defaultValue) {
        if (value != null && !value.toString().isBlank()) {
            return value.toString();
        }
        return fallback == null || fallback.isBlank() ? defaultValue : fallback;
    }
}