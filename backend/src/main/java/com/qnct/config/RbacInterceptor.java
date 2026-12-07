package com.qnct.config;

import com.qnct.security.DataScopeContext;
import com.qnct.security.DataScopeContext.Scope;
import com.qnct.security.LoginUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.List;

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

    private final JdbcTemplate jdbc;

    public RbacInterceptor(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof LoginUser user) {
            Scope scope = parseScope(user.getDataScope());
            String city = null;
            if (scope == Scope.REGION) {
                city = cityOf(user.getOrgId());
                if (city == null || city.isBlank()) {
                    response.setStatus(403);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write(
                            "{\"code\":403,\"msg\":\"数据范围缺少归属市州，已拒绝访问\",\"data\":null}");
                    return false;
                }
            }
            DataScopeContext.set(scope, user.getOrgId(), user.getId(), user.getRoleKey(), city);
        }
        return true;
    }

    /** REGION 账号按机构所在城市过滤，需在请求入口解析一次，避免业务层重复查库。 */
    private String cityOf(Long orgId) {
        if (orgId == null || orgId == 0L) {
            return null;
        }
        try {
            List<String> cities = jdbc.queryForList(
                    "SELECT city FROM sys_org WHERE id = ? AND deleted = 0", String.class, orgId);
            return cities.isEmpty() ? null : cities.get(0);
        } catch (Exception e) {
            return null;
        }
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
