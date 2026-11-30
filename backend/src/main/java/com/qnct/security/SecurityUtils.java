package com.qnct.security;

import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** 当前登录用户解析；身份或身份字段缺失时失败关闭，不使用演示身份兜底。 */
public final class SecurityUtils {

    private SecurityUtils() {}

    public static LoginUser current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof LoginUser user)) {
            throw missingIdentity();
        }
        return user;
    }

    public static Long userId() {
        LoginUser user = current();
        if (user.getId() == null) {
            throw missingIdentity();
        }
        return user.getId();
    }

    public static Long orgId() {
        LoginUser user = current();
        if (user.getOrgId() == null) {
            throw missingIdentity();
        }
        return user.getOrgId();
    }

    public static String realName() {
        LoginUser user = current();
        if (user.getRealName() == null || user.getRealName().isBlank()) {
            throw missingIdentity();
        }
        return user.getRealName();
    }

    private static AuthenticationCredentialsNotFoundException missingIdentity() {
        return new AuthenticationCredentialsNotFoundException("当前登录用户身份无效");
    }
}
