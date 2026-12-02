package com.qnct.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.config.RequestTraceFilter;
import com.qnct.entity.SysAuditLog;
import com.qnct.entity.SysAuditSnapshot;
import com.qnct.security.LoginUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 全量写请求审计过滤器：
 * - 所有 POST/PUT/PATCH/DELETE 都写一条 sys_audit_log；
 * - 命中 AuditSnapshotRegistry 规则时，额外写字段级 before/after 快照；
 * - 审计逻辑失败只记 warn，绝不影响业务响应。
 */
@Slf4j
@Component
public class AuditLogFilter extends OncePerRequestFilter {

    private static final Set<String> MUTATING = Set.of("POST", "PUT", "PATCH", "DELETE");
    private static final String SUCCESS = "SUCCESS";
    private static final String FAIL = "FAIL";

    private final AuditSnapshotRegistry registry;
    private final AuditLogWriter writer;
    private final AuditPayloadSanitizer sanitizer;
    private final ObjectMapper objectMapper;
    private final int maxBodyBytes;
    private final boolean enabled;

    public AuditLogFilter(AuditSnapshotRegistry registry, AuditLogWriter writer,
                          AuditPayloadSanitizer sanitizer, ObjectMapper objectMapper,
                          @Value("${app.audit.max-body-bytes:65536}") int maxBodyBytes,
                          @Value("${app.audit.enabled:true}") boolean enabled) {
        this.registry = registry;
        this.writer = writer;
        this.sanitizer = sanitizer;
        this.objectMapper = objectMapper;
        this.maxBodyBytes = Math.max(4096, maxBodyBytes);
        this.enabled = enabled;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (!enabled || !MUTATING.contains(request.getMethod().toUpperCase())) {
            return true;
        }
        if (uri.startsWith("/actuator") || uri.startsWith("/error")) {
            return true;
        }
        // SSE 是流式响应，不缓存响应体；AI 对话不属于数据变更
        return uri.endsWith("/ai/chat");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        long startedAt = System.currentTimeMillis();
        String path = request.getRequestURI();

        HttpServletRequest effectiveRequest = request;
        byte[] requestBody = null;
        if (isJson(request) && request.getContentLengthLong() >= 0
                && request.getContentLengthLong() <= maxBodyBytes) {
            try {
                requestBody = request.getInputStream().readAllBytes();
                effectiveRequest = new CachedBodyRequestWrapper(request, requestBody);
            } catch (Exception e) {
                log.warn("审计读取请求体失败 uri={}: {}", path, e.getMessage());
            }
        }

        Object body = parseBody(requestBody);
        AuditSnapshotRegistry.MatchedRule matched = null;
        Map<String, Object> before = null;
        try {
            matched = registry.match(request.getMethod(), path, body);
            if (matched != null && matched.rule().mode() == AuditSnapshotRule.SnapshotMode.UPDATE
                    && matched.resourceKey() != null) {
                before = writer.load(matched.rule(), matched.resourceKey());
            }
        } catch (Exception e) {
            log.warn("审计前置快照失败 uri={}: {}", path, e.getMessage());
        }

        ContentCachingResponseWrapper responseWrapper = new ContentCachingResponseWrapper(response);
        Throwable failure = null;
        try {
            chain.doFilter(effectiveRequest, responseWrapper);
        } catch (IOException | ServletException | RuntimeException e) {
            failure = e;
            throw e;
        } catch (Error e) {
            failure = e;
            throw e;
        } finally {
            byte[] responseBody = responseWrapper.getContentAsByteArray();
            int httpStatus = responseWrapper.getStatus();
            try {
                responseWrapper.copyBodyToResponse();
            } catch (Exception e) {
                log.warn("审计回写响应体失败 uri={}: {}", path, e.getMessage());
            }
            try {
                record(request, effectiveRequest, path, requestBody, body, matched, before,
                        responseBody, httpStatus, failure, startedAt);
            } catch (Exception e) {
                log.warn("审计日志写入失败 uri={}: {}", path, e.getMessage());
            }
        }
    }

    private void record(HttpServletRequest original, HttpServletRequest effective, String path,
                        byte[] requestBody, Object body, AuditSnapshotRegistry.MatchedRule matched,
                        Map<String, Object> before, byte[] responseBody, int httpStatus,
                        Throwable failure, long startedAt) {
        ResultInfo resultInfo = parseResult(responseBody, httpStatus, failure);
        boolean success = resultInfo.success();

        Actor actor = resolveActor(original, body);
        SysAuditLog logRow = new SysAuditLog();
        logRow.setUserId(actor.userId());
        logRow.setUsername(actor.username());
        logRow.setRealName(actor.realName());
        logRow.setOrgId(actor.orgId());
        logRow.setMethod(original.getMethod());
        logRow.setUrl(truncate(path + queryString(original), 255));
        logRow.setIp(clientIp(original));
        logRow.setUserAgent(truncate(original.getHeader("User-Agent"), 255));
        logRow.setRequestParams(requestParamsJson(effective, body, requestBody));
        logRow.setResponseStatus(resultInfo.code() != 0 ? resultInfo.code() : httpStatus);
        logRow.setResult(success ? SUCCESS : FAIL);
        logRow.setDurationMs((int) Math.min(Integer.MAX_VALUE, System.currentTimeMillis() - startedAt));
        logRow.setOperateTime(LocalDateTime.now());

        AuditSnapshotRule rule = matched == null ? null : matched.rule();
        if (rule != null) {
            logRow.setModule(rule.module());
            logRow.setAction(rule.action());
            logRow.setResourceType(rule.resourceType());
            logRow.setResourceId(numericOrNull(matched.resourceKey()));
        } else {
            logRow.setModule(moduleOf(path));
            logRow.setAction(truncate(original.getMethod().toUpperCase() + " " + lastSegment(path), 64));
            logRow.setResourceType("API");
        }

        SysAuditSnapshot snapshot = null;
        if (rule != null && success) {
            snapshot = buildSnapshot(rule, matched.resourceKey(), body, responseBody, before);
        }
        writer.persist(logRow, snapshot);
    }

    private SysAuditSnapshot buildSnapshot(AuditSnapshotRule rule, String key, Object requestBody,
                                           byte[] responseBody, Map<String, Object> before) {
        Object beforeValue = before == null ? null : sanitizer.sanitize(before);
        Object afterValue;
        if (rule.mode() == AuditSnapshotRule.SnapshotMode.CREATE) {
            Object requested = sanitizer.sanitize(requestBody);
            Object responded = sanitizer.sanitize(responseData(responseBody));
            afterValue = mergeCreateSnapshot(requested, responded);
        } else {
            afterValue = sanitizer.sanitize(writer.load(rule, key));
        }
        if (beforeValue == null && afterValue == null) {
            return null;
        }
        List<String> changed = writer.changedFields(beforeValue, afterValue);
        if (changed.isEmpty() && rule.mode() != AuditSnapshotRule.SnapshotMode.CREATE) {
            return null;
        }
        SysAuditSnapshot snapshot = new SysAuditSnapshot();
        snapshot.setResourceType(rule.resourceType());
        snapshot.setResourceKey(truncate(key, 128));
        snapshot.setOperation(rule.mode() == AuditSnapshotRule.SnapshotMode.CREATE ? "CREATE"
                : rule.method().toUpperCase());
        snapshot.setBeforeJson(beforeValue == null ? null : sanitizer.toJson(beforeValue));
        snapshot.setAfterJson(afterValue == null ? null : sanitizer.toJson(afterValue));
        snapshot.setChangedFields(truncate(String.join(",", changed), 1024));
        snapshot.setTraceId(truncate(MDC.get(RequestTraceFilter.MDC_KEY), 64));
        snapshot.setCreateTime(LocalDateTime.now());
        return snapshot;
    }

    private Object mergeCreateSnapshot(Object requested, Object responded) {
        if (requested instanceof Map<?, ?> req && responded instanceof Map<?, ?> resp) {
            Map<String, Object> merged = new LinkedHashMap<>();
            req.forEach((key, value) -> merged.put(String.valueOf(key), value));
            resp.forEach((key, value) -> merged.put(String.valueOf(key), value));
            return merged;
        }
        return responded != null ? responded : requested;
    }

    private String requestParamsJson(HttpServletRequest request, Object body, byte[] requestBody) {
        if (body != null) {
            return sanitizer.toJson(body);
        }
        Map<String, Object> params = new LinkedHashMap<>();
        request.getParameterMap().forEach((key, values) -> {
            if (values == null || values.length == 0) {
                params.put(key, null);
            } else if (values.length == 1) {
                params.put(key, values[0]);
            } else {
                params.put(key, List.of(values));
            }
        });
        if (params.isEmpty() && requestBody != null && requestBody.length > 0) {
            return truncate(new String(requestBody, StandardCharsets.UTF_8), maxBodyBytes);
        }
        return params.isEmpty() ? null : sanitizer.toJson(params);
    }

    private Object parseBody(byte[] requestBody) {
        if (requestBody == null || requestBody.length == 0) {
            return null;
        }
        try {
            return objectMapper.readValue(requestBody, Object.class);
        } catch (Exception e) {
            return null;
        }
    }

    private ResultInfo parseResult(byte[] responseBody, int httpStatus, Throwable failure) {
        if (failure != null) {
            return new ResultInfo(500, false);
        }
        if (responseBody == null || responseBody.length == 0) {
            return new ResultInfo(httpStatus < 400 ? 0 : httpStatus, httpStatus < 400);
        }
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            if (root != null && root.has("code")) {
                int code = root.path("code").asInt(httpStatus < 400 ? 0 : httpStatus);
                return new ResultInfo(code, code == 0 && httpStatus < 400);
            }
        } catch (Exception ignored) {
            // 非 JSON 响应按 HTTP 状态判断
        }
        return new ResultInfo(httpStatus < 400 ? 0 : httpStatus, httpStatus < 400);
    }

    private Object responseData(byte[] responseBody) {
        if (responseBody == null || responseBody.length == 0) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            if (root != null && root.has("data") && !root.get("data").isNull()) {
                return objectMapper.convertValue(root.get("data"), Object.class);
            }
        } catch (Exception ignored) {
            // 忽略
        }
        return null;
    }

    private Actor resolveActor(HttpServletRequest request, Object body) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated()) {
            Object principal = auth.getPrincipal();
            if (principal instanceof LoginUser user) {
                return new Actor(user.getId(), user.getUsername(), user.getRealName(), user.getOrgId());
            }
            if (principal instanceof Long orgId) {
                return new Actor(null, "API_KEY:" + orgId, null, orgId);
            }
        }
        if (request.getRequestURI().contains("/auth/login") && body instanceof Map<?, ?> map) {
            Object username = map.get("username");
            return new Actor(null, username == null ? null : String.valueOf(username), null, null);
        }
        return new Actor(null, "anonymous", null, null);
    }

    private String moduleOf(String path) {
        if (path.startsWith("/api/v1/admin/rbac")) return "RBAC";
        if (path.startsWith("/api/v1/admin/dict")) return "DICT";
        if (path.startsWith("/api/v1/admin/audit-center")) return "AUDIT";
        if (path.startsWith("/api/v1/gov/factors")) return "FACTOR";
        if (path.startsWith("/api/v1/gov/verification")) return "VERIFICATION";
        if (path.startsWith("/api/v1/gov/review")) return "REVIEW";
        if (path.startsWith("/api/v1/gov/inspection")) return "INSPECTION";
        if (path.startsWith("/api/v1/enterprise/passport")) return "PASSPORT";
        if (path.startsWith("/api/v1/enterprise/rectify")) return "RECTIFY";
        if (path.startsWith("/api/v1/enterprise/package")) return "PACKAGE";
        if (path.startsWith("/api/v1/enterprise/report")) return "REPORT";
        if (path.startsWith("/api/v1/enterprise/carbon-account")) return "CARBON_ACCOUNT";
        if (path.startsWith("/api/v1/national/blacklist")) return "BLACKLIST";
        if (path.startsWith("/api/v1/national/issuance")) return "NATIONAL_ISSUE";
        if (path.startsWith("/api/v1/national/cbam")) return "CBAM_CERT";
        if (path.startsWith("/api/v1/agency")) return "AGENCY";
        if (path.startsWith("/api/v1/auth")) return "AUTH";
        if (path.startsWith("/api/v1/register")) return "REGISTER";
        return "OTHER";
    }

    private String lastSegment(String path) {
        if (path == null || path.isBlank()) {
            return "";
        }
        String clean = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        int idx = clean.lastIndexOf('/');
        return idx >= 0 ? clean.substring(idx + 1) : clean;
    }

    private String queryString(HttpServletRequest request) {
        String query = request.getQueryString();
        return query == null || query.isBlank() ? "" : "?" + query;
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return truncate((comma > 0 ? forwarded.substring(0, comma) : forwarded).trim(), 64);
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return truncate(realIp.trim(), 64);
        }
        return truncate(request.getRemoteAddr(), 64);
    }

    private boolean isJson(HttpServletRequest request) {
        String contentType = request.getContentType();
        return contentType != null && contentType.toLowerCase().contains("application/json");
    }

    private Long numericOrNull(String value) {
        if (value == null) {
            return null;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }

    private record Actor(Long userId, String username, String realName, Long orgId) {
    }

    private record ResultInfo(int code, boolean success) {
    }
}
