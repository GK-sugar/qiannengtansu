package com.qnct.config;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 开放 API Key 过滤器：
 *   - 路径前缀 /api/v1/open/**
 *   - Header: X-API-Key
 *   - Key 只存 SHA-256 哈希；按接口校验 scope；按 key 做分钟级限流（单实例内存窗口）；
 *   - 验通过后在 SecurityContext 里注入一个"虚拟认证主体"，让下游业务代码能拿到 org_id / role_key。
 */
@Component
public class APIKeyAuthFilter extends OncePerRequestFilter {

    private static final Set<String> OPEN_PREFIXES = Set.of("/api/v1/open/");
    public static final String HEADER_KEY = "X-API-Key";

    /** keyId -> [当前分钟窗口, 本窗口调用次数] */
    private static final Map<Long, long[]> RATE_WINDOWS = new ConcurrentHashMap<>();

    private final com.qnct.service.OpenApiKeyService keyService;

    public APIKeyAuthFilter(com.qnct.service.OpenApiKeyService keyService) {
        this.keyService = keyService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String path = req.getRequestURI();
        boolean openPath = OPEN_PREFIXES.stream().anyMatch(path::startsWith);
        if (!openPath) {
            chain.doFilter(req, res);
            return;
        }
        String rawKey = req.getHeader(HEADER_KEY);
        if (rawKey == null || rawKey.isBlank()) {
            res.setStatus(401);
            res.setContentType("application/json;charset=UTF-8");
            res.getWriter().write("{\"code\":401,\"msg\":\"Missing X-API-Key header\"}");
            return;
        }

        var apiKey = keyService.resolve(rawKey);
        if (apiKey == null) {
            res.setStatus(401);
            res.setContentType("application/json;charset=UTF-8");
            res.getWriter().write("{\"code\":401,\"msg\":\"Invalid API Key\"}");
            return;
        }
        if ("DISABLED".equals(apiKey.getStatus()) || "EXPIRED".equals(apiKey.getStatus())) {
            res.setStatus(403);
            res.setContentType("application/json;charset=UTF-8");
            res.getWriter().write("{\"code\":403,\"msg\":\"API Key is " + apiKey.getStatus() + "\"}");
            return;
        }
        boolean adminKey = "admin".equalsIgnoreCase(apiKey.getRoleKey());
        // 按接口前缀校验 scope（admin key 放行）
        String required = requiredScope(path);
        if (!adminKey && !hasScope(apiKey.getScope(), required)) {
            res.setStatus(403);
            res.setContentType("application/json;charset=UTF-8");
            res.getWriter().write("{\"code\":403,\"msg\":\"Insufficient scope, required: " + required + "\"}");
            return;
        }
        // 分钟级限流（单实例内存窗口；多实例部署需换 Redis 计数）
        int limit = apiKey.getRateLimitPerMin() == null ? 600 : apiKey.getRateLimitPerMin();
        if (!adminKey && !allowRate(apiKey.getId(), limit)) {
            res.setStatus(429);
            res.setHeader("Retry-After", "60");
            res.setContentType("application/json;charset=UTF-8");
            res.getWriter().write("{\"code\":429,\"msg\":\"Rate limit exceeded: " + limit + "/min\"}");
            return;
        }
        List<SimpleGrantedAuthority> auths = List.of(
                new SimpleGrantedAuthority("ROLE_" + apiKey.getRoleKey()),
                new SimpleGrantedAuthority("SCOPE_OPEN"));
        UsernamePasswordAuthenticationToken authn = new UsernamePasswordAuthenticationToken(
                apiKey.getOrgId(), null, auths);
        authn.setDetails(new WebAuthenticationDetailsSource().buildDetails(req));
        SecurityContextHolder.getContext().setAuthentication(authn);
        // 记录调用（交给拦截器聚合）
        keyService.invoke(apiKey.getId(), path);
        chain.doFilter(req, res);
    }

    /** 路径 → 所需 scope */
    private static String requiredScope(String path) {
        if (path.startsWith("/api/v1/open/passports")) return "open:passport";
        return "open:read";
    }

    private static boolean hasScope(String scope, String required) {
        if (scope == null || scope.isBlank()) return false;
        for (String s : scope.split(",")) {
            String item = s.trim();
            if ("*".equals(item) || required.equals(item)) return true;
        }
        return false;
    }

    private static boolean allowRate(Long keyId, int limitPerMin) {
        long minute = System.currentTimeMillis() / 60000L;
        long[] window = RATE_WINDOWS.computeIfAbsent(keyId, k -> new long[]{minute, 0});
        synchronized (window) {
            if (window[0] != minute) {
                window[0] = minute;
                window[1] = 0;
            }
            if (window[1] >= limitPerMin) return false;
            window[1]++;
            return true;
        }
    }
}
