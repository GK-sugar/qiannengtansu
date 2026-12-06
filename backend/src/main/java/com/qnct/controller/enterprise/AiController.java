package com.qnct.controller.enterprise;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.qnct.common.BizException;
import com.qnct.config.RateLimit;
import com.qnct.dto.ChatRequest;
import com.qnct.entity.EmissionFactor;
import com.qnct.entity.EntActivityData;
import com.qnct.entity.GovAnomalyAlert;
import com.qnct.mapper.EmissionFactorMapper;
import com.qnct.mapper.EntActivityDataMapper;
import com.qnct.mapper.GovAnomalyAlertMapper;
import com.qnct.security.SecurityUtils;
import com.qnct.service.LlmGateway;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 企业端 · AI 碳管家（SSE 流式）
 * 回答前先从数据库组装企业实况上下文（活动数据排放、现行因子、待处理预警），
 * 再按问题关键词对 methodology_library / policy_document 做轻量检索增强（RAG），
 * 命中的标准与政策原文摘要随上下文交给模型；无 Key 时知识库降级同样携带数据实况。
 */
@RestController
@RequestMapping("/api/v1/enterprise/ai")
public class AiController {

    private static final Logger log = LoggerFactory.getLogger(AiController.class);

    private final LlmGateway llm;
    private final EntActivityDataMapper activityMapper;
    private final EmissionFactorMapper factorMapper;
    private final GovAnomalyAlertMapper alertMapper;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    public AiController(LlmGateway llm, EntActivityDataMapper activityMapper,
                        EmissionFactorMapper factorMapper, GovAnomalyAlertMapper alertMapper,
                        org.springframework.jdbc.core.JdbcTemplate jdbc) {
        this.llm = llm;
        this.activityMapper = activityMapper;
        this.factorMapper = factorMapper;
        this.alertMapper = alertMapper;
        this.jdbc = jdbc;
    }

    /** SSE：data: {delta:"..."}，结束 data: {done:true, live:boolean} */
    @PostMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @RateLimit(requests = 8, seconds = 60, key = "ent-ai:chat")
    public SseEmitter chat(@Valid @RequestBody ChatRequest req) {
        String msg = req.message() == null ? "" : req.message();
        if (msg.length() > 2000) throw new BizException(400, "消息过长，最多 2000 字");
        if (req.history() != null && req.history().size() > 20) {
            throw new BizException(400, "历史消息过多，最多 20 轮");
        }
        if (req.history() != null && req.history().stream()
                .anyMatch(h -> h.content() != null && h.content().length() > 2000)) {
            throw new BizException(400, "历史消息单条最多 2000 字");
        }
        SseEmitter emitter = new SseEmitter(120_000L);
        Long orgId = SecurityUtils.orgId();
        String context = buildDbContext(orgId) + buildRagContext(req.message());
        // 只接受真实对话角色，防止客户端伪造 system 消息覆盖系统提示词
        List<Map<String, String>> history = req.history() == null ? null : req.history().stream()
                .filter(h -> h.content() != null && !h.content().isBlank()
                        && ("user".equals(h.role()) || "assistant".equals(h.role())))
                .map(h -> Map.of("role", h.role(), "content", h.content()))
                .toList();
        String answer = llm.chat(req.message(), history, context);
        // 拆句模拟流式输出（真实 Key 场景可改为边收边发）
        new Thread(() -> {
            try {
                int step = 24;
                for (int i = 0; i < answer.length(); i += step) {
                    String chunk = answer.substring(i, Math.min(answer.length(), i + step));
                    emitter.send(SseEmitter.event().name("message").data(Map.of("delta", chunk)));

                    Thread.sleep(40);
                }
                emitter.send(SseEmitter.event().name("message").data(Map.of("done", true, "live", llm.live())));
                emitter.complete();
            } catch (IOException | InterruptedException e) {
                emitter.completeWithError(e);
            }
        }).start();
        return emitter;
    }

    /**
     * 轻量 RAG：按问题与标题的二元组重合度对 methodology_library / policy_document 打分，
     * 取命中最多的前 4 条原文摘要拼入上下文；知识库为空或查询失败时返回空串。
     */
    private String buildRagContext(String question) {
        if (question == null || question.isBlank()) {
            return "";
        }
        try {
            record Scored(String line, int score) {}
            List<Scored> scored = new java.util.ArrayList<>();
            List<Map<String, Object>> methods = jdbc.queryForList(
                    "SELECT code, title, industry, summary FROM methodology_library LIMIT 200");
            for (Map<String, Object> r : methods) {
                int s = score(question, r.get("title"), r.get("industry"));
                if (s > 0) {
                    scored.add(new Scored("【" + r.get("code") + "】" + r.get("title")
                            + (r.get("industry") == null ? "" : "（适用：" + r.get("industry") + "）")
                            + "：" + brief(r.get("summary")), s));
                }
            }
            List<Map<String, Object>> policies = jdbc.queryForList(
                    "SELECT doc_no, title, category, summary FROM policy_document LIMIT 200");
            for (Map<String, Object> r : policies) {
                int s = score(question, r.get("title"), r.get("category"));
                if (s > 0) {
                    scored.add(new Scored("【政策 " + r.get("doc_no") + "】" + r.get("title")
                            + "：" + brief(r.get("summary")), s));
                }
            }
            if (scored.isEmpty()) {
                return "";
            }
            scored.sort(java.util.Comparator.comparingInt(Scored::score).reversed());
            StringBuilder sb = new StringBuilder("【方法学与政策知识库·检索增强】");
            for (int i = 0; i < Math.min(4, scored.size()); i++) {
                sb.append(scored.get(i).line()).append('；');
            }
            return sb.toString();
        } catch (Exception e) {
            log.warn("AI 知识库检索失败，本次问答不携带知识库上下文", e);
            return "";
        }
    }

    /** 标题二元组（连续两字滑窗）在问题中的命中数 + 行业/类别整词命中加成 */
    private static int score(String question, Object title, Object tag) {
        if (title == null) return 0;
        String t = String.valueOf(title);
        int hit = 0;
        for (int i = 0; i + 2 <= t.length(); i++) {
            String bigram = t.substring(i, i + 2);
            if (bigram.chars().anyMatch(c -> c < 128)) continue; // 跳过含半角字符的片段
            if (question.contains(bigram)) hit++;
        }
        if (tag != null && question.contains(String.valueOf(tag))) hit += 3;
        return hit;
    }

    private static String brief(Object summary) {
        if (summary == null) return "";
        String s = String.valueOf(summary);
        return s.length() > 80 ? s.substring(0, 80) + "…" : s;
    }

    /** 从数据库组装当前企业实况上下文；数据库不可用时返回空串，不影响问答主流程 */
    private String buildDbContext(Long orgId) {
        StringBuilder sb = new StringBuilder();
        try {
            List<EntActivityData> acts = activityMapper.selectList(
                    new QueryWrapper<EntActivityData>().eq("org_id", orgId)
                            .orderByDesc("period").last("LIMIT 120"));
            if (!acts.isEmpty()) {
                // 各期 × 各范围排放合计（kg → t）
                Map<String, BigDecimal> sum = new TreeMap<>(Comparator.reverseOrder());
                for (EntActivityData a : acts) {
                    if (a.getPeriod() == null || a.getEmissionCo2e() == null) continue;
                    sum.merge(a.getPeriod() + " 范围" + a.getScope(), a.getEmissionCo2e(), BigDecimal::add);
                }
                sb.append("【数据库·近期排放(tCO2e)】");
                sum.forEach((k, v) -> sb.append(k).append('=')
                        .append(v.divide(BigDecimal.valueOf(1000), 1, RoundingMode.HALF_UP).toPlainString()).append('；'));
                // 最新一期主要活动数据明细
                String latest = acts.get(0).getPeriod();
                sb.append("【最新期 ").append(latest).append(" 活动数据】");
                acts.stream().filter(a -> latest.equals(a.getPeriod())).limit(8).forEach(a ->
                        sb.append(a.getActivityName()).append(' ').append(a.getQuantity()).append(a.getUnit())
                                .append("(排放").append(a.getEmissionCo2e().divide(BigDecimal.valueOf(1000), 1, RoundingMode.HALF_UP))
                                .append("t,范围").append(a.getScope()).append(')').append('；'));
            }
        } catch (Exception e) {
            log.warn("AI 上下文：近期活动排放读取失败，orgId={}", orgId, e);
        }
        try {
            List<EmissionFactor> factors = factorMapper.selectList(
                    new QueryWrapper<EmissionFactor>().eq("status", "EFFECTIVE")
                            .and(w -> w.isNull("owner_org_id").or().eq("owner_org_id", orgId))
                            .last("LIMIT 8"));
            if (!factors.isEmpty()) {
                sb.append("【现行排放因子】");
                factors.forEach(f -> sb.append(f.getFactorName()).append('=').append(f.getFactorValue())
                        .append(f.getUnit()).append('；'));
            }
        } catch (Exception e) {
            log.warn("AI 上下文：排放因子读取失败，orgId={}", orgId, e);
        }
        try {
            Long pending = alertMapper.selectCount(
                    new QueryWrapper<GovAnomalyAlert>().eq("status", "PENDING").eq("org_id", orgId));
            sb.append("【待处理预警】").append(pending == null ? 0 : pending).append(" 条");
        } catch (Exception e) {
            log.warn("AI 上下文：待处理预警统计失败，orgId={}", orgId, e);
        }
        return sb.toString();
    }
}