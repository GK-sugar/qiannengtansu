package com.qnct.config;

import com.qnct.security.LoginUser;
import com.qnct.service.BlacklistGuard;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Set;

/**
 * 黑名单冻结写拦截：被冻结企业的非只读请求直接 403（登录接口由 AuthController 单独校验）。
 */
@Component
public class BlacklistInterceptor implements HandlerInterceptor {

    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    private final BlacklistGuard guard;

    public BlacklistInterceptor(BlacklistGuard guard) {
        this.guard = guard;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (READ_METHODS.contains(request.getMethod().toUpperCase())) {
            return true;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof LoginUser user
                && "enterprise".equals(user.getRoleKey())
                && guard.isFrozen(user.getOrgId(), user.getOrgName())) {
            response.setStatus(403);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(
                    "{\"code\":403,\"msg\":\"企业已被列入黑名单并冻结，禁止写操作\",\"data\":null}");
            return false;
        }
        return true;
    }
}
