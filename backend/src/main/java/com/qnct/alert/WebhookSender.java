package com.qnct.alert;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.*;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 通用 Webhook 发送：
 *   - 钉钉 / 飞书 / 企业微信 都支持 text 类型 webhook
 *   - payload 格式统一走钉钉 text 模板（带 emoji 前缀），飞书/企微兼容
 */
final class WebhookSender {

    private static final RestTemplate REST = new RestTemplate();
    private static final ObjectMapper OM = new ObjectMapper();

    static void post(String url, String customHeaders, AlertLevel level, Map<String, Object> payload) {
        // 构造钉钉 text 格式（钉钉/飞书/企微都兼容 text 类型）
        StringBuilder sb = new StringBuilder();
        sb.append(level.emoji).append(' ').append(level.label).append(" · 黔能碳溯\n");
        sb.append("类别: ").append(payload.get("category")).append('\n');
        sb.append("主题: ").append(payload.get("subject")).append('\n');
        sb.append("详情: ").append(payload.get("detail")).append('\n');
        sb.append("SLA: ").append(payload.get("sla")).append('\n');
        sb.append("时间: ").append(payload.get("time"));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("msgtype", "text");
        Map<String, String> text = new LinkedHashMap<>();
        text.put("content", sb.toString());
        body.put("text", text);

        String json;
        try {
            json = OM.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("告警 payload 序列化失败", e);
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("User-Agent", "qnct-alert/1.0");
        if (customHeaders != null && !customHeaders.isBlank()) {
            for (String kv : customHeaders.split(",")) {
                int eq = kv.indexOf('=');
                if (eq > 0) headers.set(kv.substring(0, eq).trim(), kv.substring(eq + 1).trim());
            }
        }
        HttpEntity<String> entity = new HttpEntity<>(json, headers);
        ResponseEntity<String> resp = REST.exchange(url, HttpMethod.POST, entity, String.class);
        if (resp.getStatusCode().isError()) {
            throw new IllegalStateException("webhook responded " + resp.getStatusCode());
        }
    }

    private WebhookSender() {}
}
