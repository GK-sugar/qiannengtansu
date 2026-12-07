package com.qnct.config;

import com.qnct.security.LoginUser;
import com.qnct.service.PermissionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Set;

/**
 * 接口级 RBAC：请求 URI 命中 sys_permission 中 API 权限时，
 * 必须持有 PERM_<perm_code> 权限；未配置接口权限的 URI 继续走 URL 角色规则。
 */
@Component
public class PermissionInterceptor implements HandlerInterceptor {

    private static final Set<String> SKIP_PREFIXES = Set.of(
            "/api/v1/auth/login", "/api/v1/auth/register/", "/api/v1/public/",
            "/api/v1/open/", "/actuator/", "/error");
    private static final String DICT_ALL_ITEMS = "/api/v1/admin/dict/allItems";

    private final PermissionService permissions;
    private final AntPathMatcher matcher = new AntPathMatcher();

    public PermissionInterceptor(PermissionService permissions) {
        this.permissions = permissions;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        String uri = request.getRequestURI();
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) return true;
        for (String prefix : SKIP_PREFIXES) {
            if (uri.startsWith(prefix)) return true;
        }
        if (DICT_ALL_ITEMS.equals(uri)) return true;

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof LoginUser)) {
            return true;
        }
        for (GrantedAuthority authority : auth.getAuthorities()) {
            if ("ROLE_SUPER_ADMIN".equals(authority.getAuthority())) return true;
        }

        PermissionService.ApiRule matched = null;
        try {
            for (PermissionService.ApiRule rule : permissions.apiRulesOrThrow()) {
                if (matches(rule.pattern(), uri)) {
                    matched = rule;
                    break;
                }
            }
        } catch (Exception e) {
            // 权限规则加载失败必须拒绝，不能退化为放行
            response.setStatus(503);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(
                    "{\"code\":503,\"msg\":\"权限规则加载失败，请稍后重试\",\"data\":null}");
            return false;
        }
        if (matched == null) return true;

        String required = "PERM_" + matched.code();
        for (GrantedAuthority authority : auth.getAuthorities()) {
            if (required.equals(authority.getAuthority())) return true;
        }

        response.setStatus(403);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":403,\"msg\":\"无权访问该接口\",\"data\":null}");
        return false;
    }

    private boolean matches(String pattern, String uri) {
        if (pattern.endsWith("/**")) {
            String base = pattern.substring(0, pattern.length() - 3);
            if (uri.equals(base)) return true;
        }
        return matcher.match(pattern, uri);
    }
}
