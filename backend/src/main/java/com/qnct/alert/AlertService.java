package com.qnct.alert;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 统一告警入口：
 *   - 支持 P0_CRITICAL / P1_HIGH / P2_WARN / INFO 四级
 *   - 通道可插拔：生产配 webhook（钉钉/飞书/企微通用 JSON），自动降级到结构化日志
 *   - 同类告警 60s 去重（窗口内只发第一条 + 计数，避免告警风暴）
 *
 * 接入点（已经挂好）：
 *   - HashChainServiceImpl 验链失败 → P0
 *   - GlobalExceptionHandler 未捕获异常（5xx）→ P1
 *   - OpsScheduledTask 定时任务失败 → P1
 *   - AuthController 登录失败突增 → P1
 */
@Service
public class AlertService {

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);

    /** key = level|category|subject, value = firstFiredEpochMillis */
    private final Map<String, Long> dedup = new ConcurrentHashMap<>();
    private static final long DEDUP_WINDOW_MS = 60_000L;

    @Value("${app.alert.enabled:false}")
    private boolean enabled;

    @Value("${app.alert.webhook-url:}")
    private String webhookUrl;

    @Value("${app.alert.level-min:P2_WARN}")
    private AlertLevel levelMin;

    /**
     * 可选自定义 webhook header（钉钉需要），格式 k1=v1,k2=v2
     * 同时支持按 level 拆分 oncall webhook：
     *   app.alert.oncall-p0 = https://...  (Critical 单独群)
     *   app.alert.oncall-p1 = https://...  (High 值班群)
     *   app.alert.oncall-p2 = https://...  (Warn 工作群)
     *   app.alert.webhook-url 作为全局兜底（未配置 level 拆分时）
     */
    @Value("${app.alert.webhook-headers:}")
    private String webhookHeaders;

    @Value("${app.alert.oncall-p0:}")
    private String oncallP0;

    @Value("${app.alert.oncall-p1:}")
    private String oncallP1;

    @Value("${app.alert.oncall-p2:}")
    private String oncallP2;

    private final AtomicLong sentCounter = new AtomicLong();

    /** 发送告警（外部入口） */
    public void send(AlertLevel level, String category, String subject, String detail) {
        send(level, category, subject, detail, null);
    }

    public void send(AlertLevel level, String category, String subject, String detail, Map<String, Object> extra) {
        if (!enabled) {
            log.debug("[Alert] disabled, skip. {} {}: {}", level, category, subject);
            return;
        }
        if (!level.isEnabledBy(levelMin)) {
            return;
        }

        // 60s 去重
        String key = level + "|" + category + "|" + subject;
        long now = System.currentTimeMillis();
        Long last = dedup.put(key, now);
        if (last != null && (now - last) < DEDUP_WINDOW_MS) {
            return;
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("level", level.label);
        payload.put("category", category);
        payload.put("subject", subject);
        payload.put("detail", detail);
        payload.put("sla", level.sla);
        payload.put("time", Instant.now().toString());
        if (extra != null) payload.putAll(extra);

        // 所有告警先写 ERROR 日志（保证离线排查能找到）
        log.error("[ALERT-{}] [{}] {} — {} (sla={}) extra={}",
                level.label, category, subject, detail, level.sla, extra);

        // 有 webhook 就异步推送
        if (webhookUrl != null && !webhookUrl.isBlank()) {
            fireWebhookAsync(level, payload);
        }
        sentCounter.incrementAndGet();
    }

    @Async
    public void fireWebhookAsync(AlertLevel level, Map<String, Object> payload) {
        try {
            String target = resolveWebhook(level);
            if (target == null || target.isBlank()) return;
            WebhookSender.post(target, webhookHeaders, level, payload);
        } catch (Exception e) {
            // webhook 失败不能阻断业务，只记 warn
            log.warn("[Alert] webhook push failed: {} — payload={}", e.getMessage(), payload);
        }
    }

    /** 按 level 路由到对应值班群，拿不到的回退到全局 webhook-url */
    private String resolveWebhook(AlertLevel level) {
        if (level == AlertLevel.P0_CRITICAL && oncallP0 != null && !oncallP0.isBlank()) return oncallP0;
        if (level == AlertLevel.P1_HIGH && oncallP1 != null && !oncallP1.isBlank()) return oncallP1;
        if (level == AlertLevel.P2_WARN && oncallP2 != null && !oncallP2.isBlank()) return oncallP2;
        return webhookUrl;
    }

    /** 供健康检查/运维查询：累计发送数 */
    public long totalSent() { return sentCounter.get(); }
}
