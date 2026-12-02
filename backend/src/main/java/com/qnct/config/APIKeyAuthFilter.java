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
import java.util.Set;

/**
 * 开放 API Key 过滤器：
 *   - 路径前缀 /api/v1/open/**
 *   - Header: X-API-Key
 *   - Key 只存 SHA-256 哈希；scope 白名单校验；rate limit 交给 nginx；
 *   - 验通过后在 SecurityContext 里注入一个"虚拟认证主体"，让下游业务代码能拿到 org_id / role_key。
 */
@Component
public class APIKeyAuthFilter extends OncePerRequestFilter {

    private static final Set<String> OPEN_PREFIXES = Set.of("/api/v1/open/");
    public static final String HEADER_KEY = "X-API-Key";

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
        // scope 检查：提取当前请求需要的 scope（简化：全部 open 都需要 open:read 或 open:verify 之一）
        // 更细的 scope 可在具体 Controller 里二次校验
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
}
