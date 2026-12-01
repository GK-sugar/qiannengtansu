package com.qnct.config;

import com.qnct.security.DataScopeContext;
import com.qnct.security.DataScopeContext.Scope;
import com.qnct.security.LoginUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 数据范围拦截器：
 * 每次请求进入时，从 SecurityContext 读取 LoginUser，
 * 将 dataScope / orgId / userId / roleKey 写入 DataScopeContext（ThreadLocal），
 * 供 Controller / Service 层按权限范围强制过滤数据。
 *
 * 请求结束后清理 ThreadLocal，防止线程池复用泄漏。
 */
@Component
public class RbacInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof LoginUser user) {
            Scope scope = parseScope(user.getDataScope());
            DataScopeContext.set(scope, user.getOrgId(), user.getId(), user.getRoleKey());
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        DataScopeContext.clear();
    }

    private Scope parseScope(String dataScope) {
        if (dataScope == null) return Scope.SELF;
        return switch (dataScope.toUpperCase()) {
            case "ALL" -> Scope.ALL;
            case "REGION" -> Scope.REGION;
            case "ORG" -> Scope.ORG;
            case "SELF" -> Scope.SELF;
            default -> Scope.SELF;
        };
    }
}
