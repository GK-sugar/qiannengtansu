package com.qnct.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 审计数据脱敏与序列化：
 * - 密码、Token、密钥等字段统一替换为 ***；
 * - is_secret=1 的配置值单独打码；
 * - 超长文本截断，避免审计表被大字段撑爆。
 */
@Component
public class AuditPayloadSanitizer {

    private static final Pattern SENSITIVE_KEY = Pattern.compile(
            "(?i).*(password|passwd|pwd|token|secret|credential|api[_-]?key|access[_-]?key|private[_-]?key).*");
    private static final String MASK = "***";

    private final ObjectMapper objectMapper;
    private final int maxChars;

    public AuditPayloadSanitizer(ObjectMapper objectMapper,
                                 @org.springframework.beans.factory.annotation.Value("${app.audit.max-snapshot-bytes:65536}")
                                 int maxChars) {
        this.objectMapper = objectMapper;
        this.maxChars = Math.max(1024, maxChars);
    }

    public Object sanitize(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> out = new LinkedHashMap<>();
            boolean secretConfig = isSecretConfig(map);
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = String.valueOf(entry.getKey());
                if (isSensitiveKey(key)) {
                    out.put(key, MASK);
                } else if (secretConfig && "config_value".equalsIgnoreCase(key)) {
                    out.put(key, MASK);
                } else {
                    out.put(key, sanitize(entry.getValue()));
                }
            }
            return out;
        }
        if (value instanceof Collection<?> collection) {
            List<Object> out = new ArrayList<>(collection.size());
            for (Object item : collection) {
                out.add(sanitize(item));
            }
            return out;
        }
        if (value instanceof CharSequence || value instanceof Number || value instanceof Boolean) {
            String text = String.valueOf(value);
            return text.length() > maxChars ? text.substring(0, maxChars) + "…" : value;
        }
        if (value instanceof TemporalAccessor || value instanceof java.util.Date
                || value instanceof BigDecimal || value instanceof Enum<?>) {
            return String.valueOf(value);
        }
        return String.valueOf(value);
    }

    public String toJson(Object value) {
        Object sanitized = sanitize(value);
        try {
            String json = objectMapper.writeValueAsString(sanitized);
            if (json.length() <= maxChars) {
                return json;
            }
            // 截断时仍返回合法 JSON，避免快照表里存半截字符串导致前端无法解析
            return objectMapper.writeValueAsString(Map.of(
                    "_truncated", true,
                    "preview", json.substring(0, Math.max(0, maxChars - 64))));
        } catch (Exception e) {
            String text = String.valueOf(sanitized);
            return text.length() > maxChars ? text.substring(0, maxChars) : text;
        }
    }

    private boolean isSensitiveKey(String key) {
        return key != null && SENSITIVE_KEY.matcher(key).matches();
    }

    private boolean isSecretConfig(Map<?, ?> map) {
        Object secret = map.get("is_secret");
        if (secret == null) {
            secret = map.get("isSecret");
        }
        if (secret instanceof Boolean b) {
            return b;
        }
        if (secret instanceof Number n) {
            return n.intValue() != 0;
        }
        return secret != null && ("1".equals(String.valueOf(secret)) || "true".equalsIgnoreCase(String.valueOf(secret)));
    }
}
